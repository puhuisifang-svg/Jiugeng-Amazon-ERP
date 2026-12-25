package com.jiugeng.erp.launch;

import com.jiugeng.erp.objectstorage.ImagePreviews;
import com.jiugeng.erp.objectstorage.PrivateObjectStorage;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class CandidatePicturesTest {
    private final PrivateObjectStorage storage=mock(PrivateObjectStorage.class);
    private final CandidatePictures.File file=new CandidatePictures.File("owner","photo","sample.png","image/png");
    private final String bucket="candidate-images",thumb="photo-800-v1.jpg";
    private final DataSourceTransactionManager manager=new DataSourceTransactionManager(
        new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";DB_CLOSE_DELAY=-1"));
    private final JdbcClient db=JdbcClient.create(manager.getDataSource());
    private CandidatePictures service(){return new CandidatePictures(db,storage,new ImagePreviews());}
    private byte[] source()throws IOException {
        var stream=new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1000,500,BufferedImage.TYPE_INT_ARGB),"png",stream);
        return stream.toByteArray();
    }
    @Test void newUploadKeepsOriginalBytesAndIndependentReusablePreview()throws Exception {
        when(storage.enabled()).thenReturn(true);
        var pictures=service();
        var original=source();
        new TransactionTemplate(manager).executeWithoutResult(t->pictures.store(file.id(),original));
        var preview=pictures.preview(file);
        assertThat(ImageIO.read(new ByteArrayInputStream(preview)).getWidth()).isEqualTo(800);
        verify(storage).put(bucket,file.id(),original);
        verify(storage).put(bucket,thumb,preview);
        verify(storage,never()).read(anyString(),anyString());
        when(storage.read(bucket,thumb)).thenReturn(Optional.of(preview));
        var cold=service();
        assertThat(cold.preview(file)).isEqualTo(preview);
        assertThat(cold.preview(file)).isEqualTo(preview);
        verify(storage,times(1)).read(bucket,thumb);
        when(storage.read(bucket,file.id())).thenReturn(Optional.of(original));
        assertThat(cold.original(file)).isEqualTo(original);
        verify(storage,never()).delete(anyString(),anyString());
    }
    @Test void missingLegacyObjectsBackfillButCloudErrorsDoNotTriggerFallback()throws Exception {
        when(storage.enabled()).thenReturn(true);
        var original=source();
        db.sql("CREATE TABLE launch_attachment (kind VARCHAR,entity_id VARCHAR,id VARCHAR,file_data BLOB)").update();
        db.sql("INSERT INTO launch_attachment VALUES ('CANDIDATE','owner','photo',:data)").param("data",original).update();
        var preview=service().preview(file);
        verify(storage).put(bucket,file.id(),original);
        verify(storage).put(bucket,thumb,preview);
        when(storage.read(bucket,file.id())).thenReturn(Optional.of(original));
        assertThat(service().preview(file)).isEqualTo(preview);
        verify(storage,times(1)).put(bucket,file.id(),original);
        when(storage.read(bucket,thumb)).thenThrow(new IOException());
        assertThatThrownBy(()->service().preview(file)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("503");
        verify(storage,times(2)).put(bucket,thumb,preview);
    }
    @Test void failedUploadRollsBackBothKeysAndDoesNotWarmCache()throws Exception {
        var pictures=service();
        var original=source();
        when(storage.enabled()).thenReturn(true);
        doThrow(new IOException()).when(storage).put(eq(bucket),eq(thumb),any());
        assertThatThrownBy(()->new TransactionTemplate(manager).executeWithoutResult(t->pictures.store(file.id(),original)))
            .isInstanceOf(ResponseStatusException.class).hasMessageContaining("503");
        verify(storage).delete(bucket,file.id());
        verify(storage).delete(bucket,thumb);
        when(storage.read(bucket,thumb)).thenThrow(new IOException());
        assertThatThrownBy(()->pictures.preview(file)).hasMessageContaining("503");
    }
    @Test void invalidImageIsRejectedBeforeAnyUpload(){
        assertThatThrownBy(()->service().store(file.id(),new byte[]{1,2,3})).hasMessageContaining("400");
        verifyNoInteractions(storage);
    }
}
