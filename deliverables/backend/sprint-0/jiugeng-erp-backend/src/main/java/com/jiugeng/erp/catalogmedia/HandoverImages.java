package com.jiugeng.erp.catalogmedia;

import com.jiugeng.erp.iam.AuthenticatedActor;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Stores a controlled display copy. Original development files remain untouched. */
@Service @Profile("!mock") @Transactional
public class HandoverImages {
    private final CatalogImageService images;
    HandoverImages(CatalogImageService images){this.images=images;}

    public String importSku(String name,byte[] bytes,AuthenticatedActor actor){
        return upload(CatalogImageGateway.Purpose.SKU_MAIN,name,bytes,actor);
    }
    public String importSample(String name,byte[] bytes,String reservedLocation,AuthenticatedActor actor){
        String id=upload(CatalogImageGateway.Purpose.SAMPLE_IMAGE,name,bytes,actor);
        try {
            images.attach(id,CatalogImageGateway.Purpose.SAMPLE_IMAGE,"SAMPLE_LOCATION",reservedLocation,actor);
        } catch(CatalogImageGateway.AttachmentException e){
            throw new ResponseStatusException(HttpStatusCode.valueOf(e.status()),e.getMessage());
        }
        return id;
    }
    private String upload(CatalogImageGateway.Purpose purpose,String name,byte[] bytes,AuthenticatedActor actor){
        try {
            var copy=displayCopy(bytes);
            return images.upload(purpose,copy==bytes?name:"sample-display.jpg",copy,actor).id();
        } catch(CatalogImageException e){
            throw new ResponseStatusException(HttpStatusCode.valueOf(e.status()),e.getMessage());
        } catch(IOException e){
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,"无法处理图片，请确认原图完整且格式正确");
        }
    }
    static byte[] displayCopy(byte[] bytes)throws IOException{
        if(bytes==null||bytes.length==0||bytes.length>20*1024*1024)throw new IOException("Image size");
        try(var input=new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))){
            var readers=ImageIO.getImageReaders(input);
            if(!readers.hasNext())throw new IOException("Unknown image");
            var reader=readers.next();
            try {
                reader.setInput(input,true,true);
                int w=reader.getWidth(0),h=reader.getHeight(0);
                if(w<=0||h<=0||w>60000||h>60000||(long)w*h>60_000_000L)throw new IOException("Image dimensions");
                if(bytes.length<=LocalCatalogImageStore.MAX_BYTES && Math.max(w,h)<=LocalCatalogImageStore.MAX_DIMENSION
                        &&(long)w*h<=LocalCatalogImageStore.MAX_PIXELS)return bytes;
                int subsample=(Math.max(w,h)+2047)/2048;
                var options=reader.getDefaultReadParam();
                options.setSourceSubsampling(subsample,subsample,0,0);
                var source=reader.read(0,options);
                var copy=new BufferedImage(source.getWidth(),source.getHeight(),BufferedImage.TYPE_INT_RGB);
                var g=copy.createGraphics();
                try{g.drawImage(source,0,0,Color.WHITE,null);}finally{g.dispose();}
                var out=new ByteArrayOutputStream();
                if(!ImageIO.write(copy,"jpeg",out))throw new IOException("JPEG unavailable");
                return out.toByteArray();
            }finally{reader.dispose();}
        }
    }
}
