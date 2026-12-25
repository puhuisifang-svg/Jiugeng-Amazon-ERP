package com.jiugeng.erp.objectstorage;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.stream.IntStream;
import org.springframework.stereotype.Component;

/** Reusable derived data only. Authorize the immutable file reference before every cache lookup. */
@Component
public final class ImagePreviews {
    private static final int MAX_BYTES=24*1024*1024;
    private final LinkedHashMap<String,byte[]> cache=new LinkedHashMap<>(32,.75f,true);
    private final Object[] locks=IntStream.range(0,16).mapToObj(i->new Object()).toArray();
    private int bytes;
    @FunctionalInterface public interface Loader {byte[] load() throws IOException;}

    public byte[] get(String key,Loader loader) throws IOException {
        synchronized(locks[Math.floorMod(key.hashCode(),locks.length)]){
            byte[] data;
            synchronized(cache){data=cache.get(key);}
            if(data!=null)return data;
            data=loader.load();
            if(data.length==0||data.length>1024*1024)throw new IOException("预览大小异常");
            synchronized(cache){
                cache.put(key,data);
                bytes+=data.length;
                var it=cache.values().iterator();
                while(bytes>MAX_BYTES||cache.size()>512){
                    bytes-=it.next().length;
                    it.remove();
                }
            }
            return data;
        }
    }

    private static void validate(boolean valid,String reason)throws IOException{
        if(!valid)throw new IOException(reason);
    }
    /** Cards only. Subsample large originals before decoding, never upscale or change the source file. */
    public static byte[] jpeg(byte[] source) throws IOException {
        try(var in=javax.imageio.ImageIO.createImageInputStream(new java.io.ByteArrayInputStream(source));
            var out=new java.io.ByteArrayOutputStream()){
            var readers=javax.imageio.ImageIO.getImageReaders(in);
            validate(readers.hasNext(),"图片无法读取");
            var reader=readers.next();
            try{
                reader.setInput(in);
                int w=reader.getWidth(0),h=reader.getHeight(0);
                validate(w>0&&h>0&&(long)w*h<=60_000_000L,"请使用 6000 万像素以内的参考图");
                var params=reader.getDefaultReadParam();
                int step=Math.max(1,Math.max(w,h)/900);
                params.setSourceSubsampling(step,step,0,0);
                var src=reader.read(0,params);
                double ratio=Math.min(1,800.0/Math.max(src.getWidth(),src.getHeight()));
                var thumb=new java.awt.image.BufferedImage(Math.max(1,(int)(src.getWidth()*ratio)),
                    Math.max(1,(int)(src.getHeight()*ratio)),java.awt.image.BufferedImage.TYPE_INT_RGB);
                var g=thumb.createGraphics();
                try{
                    g.setColor(java.awt.Color.WHITE);g.fillRect(0,0,thumb.getWidth(),thumb.getHeight());
                    g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    g.drawImage(src,0,0,thumb.getWidth(),thumb.getHeight(),null);
                }finally{g.dispose();}
                javax.imageio.ImageIO.write(thumb,"jpeg",out);
                validate(out.size()>0&&out.size()<=1048576,"预览生成失败");
                return out.toByteArray();
            }finally{reader.dispose();}
        }catch(java.io.IOException e){throw new IOException("图片格式无效");}
    }
}
