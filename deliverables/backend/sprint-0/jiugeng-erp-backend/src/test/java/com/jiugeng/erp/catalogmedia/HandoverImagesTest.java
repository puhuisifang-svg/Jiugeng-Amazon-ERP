package com.jiugeng.erp.catalogmedia;

import static org.assertj.core.api.Assertions.*;
import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class HandoverImagesTest {
    @Test void preservesNormalFilesAndCreatesBoundedDisplayCopiesOnlyWhenNeeded()throws IOException{
        var thumb=png(320,120);
        assertThat(HandoverImages.displayCopy(thumb)).isSameAs(thumb);
        var large=png(4200,120);
        var copy=ImageIO.read(new ByteArrayInputStream(HandoverImages.displayCopy(large)));
        assertThat(copy.getWidth()).isPositive().isLessThanOrEqualTo(2048);
        assertThat(ImageIO.read(new ByteArrayInputStream(large)).getWidth()).isEqualTo(4200);
    }

    @Test void unreadableInputFailsClosed(){
        assertThatThrownBy(()->HandoverImages.displayCopy(new byte[]{1,2,3})).isInstanceOf(IOException.class);
    }

    private byte[] png(int width,int height)throws IOException{
        var out=new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB),"png",out);
        return out.toByteArray();
    }
}
