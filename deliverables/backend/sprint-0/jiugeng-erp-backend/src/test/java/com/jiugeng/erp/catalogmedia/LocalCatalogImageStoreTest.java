package com.jiugeng.erp.catalogmedia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalCatalogImageStoreTest {
    @Test void storesOneNormalizedWaybillAndOneLosslessThumbnail(@TempDir java.nio.file.Path directory)throws Exception {
        var store=new LocalCatalogImageStore(directory.toString());
        var objects=org.mockito.Mockito.mock(com.jiugeng.erp.objectstorage.PrivateObjectStorage.class);
        store.configureStorage(objects);
        var source=new java.awt.image.BufferedImage(800,600,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var g=source.createGraphics();
        g.setColor(java.awt.Color.WHITE);g.fillRect(0,0,400,600);g.dispose();
        var jpg=new java.io.ByteArrayOutputStream();javax.imageio.ImageIO.write(source,"jpg",jpg);
        var bytes=jpg.toByteArray();
        // APP1 with a synthetic little-endian EXIF orientation of 6 (90 degrees clockwise).
        var photo=new java.io.ByteArrayOutputStream();photo.write(bytes,0,2);
        photo.write(java.util.HexFormat.of().parseHex("ffe1002245786966000049492a0008000000010012010300010000000600000000000000"));
        photo.write(bytes,2,bytes.length-2);
        var saved=store.storeWaybill(photo.toByteArray());
        org.mockito.Mockito.verify(objects,org.mockito.Mockito.times(2)).put(org.mockito.ArgumentMatchers.eq("catalog-images"),
            org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.any());
        assertThat(saved.storedMediaType()).isEqualTo("image/jpeg");
        assertThat(saved.thumbnailMediaType()).isEqualTo("image/png");
        assertThat(saved.width()).isEqualTo(600);assertThat(saved.height()).isEqualTo(800);
        var original=store.read(saved.originalKey());
        assertThat(new String(original,java.nio.charset.StandardCharsets.ISO_8859_1)).doesNotContain("Exif");
        var decoded=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(original));
        assertThat(decoded.getRGB(100,100)&255).isGreaterThan(240);
        assertThat(decoded.getRGB(100,700)&255).isLessThan(15);
        var small=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(saved.thumbnailBytes()));
        assertThat(small.getWidth()).isEqualTo(240);assertThat(small.getHeight()).isEqualTo(320);
        assertThatThrownBy(()->store.storeWaybill(new byte[LocalCatalogImageStore.MAX_BYTES+1])).isInstanceOf(CatalogImageException.class);
        assertThatThrownBy(()->store.storeWaybill(new byte[]{1,2})).isInstanceOf(CatalogImageException.class);
    }
    private static final byte[] ONE_PIXEL_WEBP = Base64.getDecoder().decode(
            "UklGRiIAAABXRUJQVlA4IBYAAAAwAQCdASoBAAEAAUAmJaQAA3AA/v89WAAAAA==");

    @Test
    void decodesWebpAndStoresNormalizedProtectedPng(@TempDir java.nio.file.Path directory) throws Exception {
        LocalCatalogImageStore store = new LocalCatalogImageStore(directory.toString());

        CatalogImageStore.StoredImage image = store.store(ONE_PIXEL_WEBP);

        assertThat(image.sourceMediaType()).isEqualTo("image/webp");
        assertThat(image.storedMediaType()).isEqualTo("image/png");
        assertThat(image.width()).isEqualTo(1);
        assertThat(image.height()).isEqualTo(1);
        assertThat(store.read(image.originalKey())).startsWith((byte) 0x89, (byte) 'P', (byte) 'N', (byte) 'G');
        assertThat(Files.isRegularFile(directory.resolve(image.thumbnailKey()))).isTrue();
    }

    @Test
    void rejectsPayloadLargerThanFiveMegabytes(@TempDir java.nio.file.Path directory) {
        LocalCatalogImageStore store = new LocalCatalogImageStore(directory.toString());

        assertThatThrownBy(() -> store.store(new byte[LocalCatalogImageStore.MAX_BYTES + 1]))
                .isInstanceOf(CatalogImageException.class)
                .extracting(exception -> ((CatalogImageException) exception).code())
                .isEqualTo("CATALOG_IMAGE_TOO_LARGE");
    }

    @Test void keepsDimensionsAndAlphaAndReducesPhotographicBytes(@TempDir java.nio.file.Path directory)throws Exception {
        var source=new java.awt.image.BufferedImage(1600,1200,java.awt.image.BufferedImage.TYPE_INT_RGB);
        for(int y=0;y<1200;y++)for(int x=0;x<1600;x++)source.setRGB(x,y,((x*255/1600)<<16)|((y*255/1200)<<8)|((x+y)%256));
        var input=new java.io.ByteArrayOutputStream();javax.imageio.ImageIO.write(source,"jpg",input);
        var decoded=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(input.toByteArray()));
        var old=new java.io.ByteArrayOutputStream();long baseline=System.nanoTime();javax.imageio.ImageIO.write(decoded,"png",old);long oldNanos=System.nanoTime()-baseline;
        var store=new LocalCatalogImageStore(directory.toString());long start=System.nanoTime();var asset=store.store(input.toByteArray());long newNanos=System.nanoTime()-start;
        assertThat(store.store(input.toByteArray(),false).storedMediaType()).isEqualTo("image/png");
        byte[] bytes=store.read(asset.originalKey());var image=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(bytes));
        assertThat(asset.storedMediaType()).isEqualTo("image/jpeg");assertThat(image.getWidth()).isEqualTo(1600);assertThat(image.getHeight()).isEqualTo(1200);
        var thumb=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(store.read(asset.thumbnailKey())));assertThat(thumb.getWidth()).isEqualTo(320);assertThat(thumb.getHeight()).isEqualTo(240);
        assertThat(bytes.length).isLessThan(old.size());
        long difference=0;for(int y=0;y<1200;y+=8)for(int x=0;x<1600;x+=8)for(int shift:new int[]{0,8,16})difference+=Math.abs(((decoded.getRGB(x,y)>>shift)&255)-((image.getRGB(x,y)>>shift)&255));
        assertThat(difference/(200d*150*3)).isLessThan(5);
        System.out.printf("IMAGE_BENCH synthetic 1600x1200 baseline_png_bytes=%d new_jpeg_bytes=%d baseline_png_encode_ms=%.1f new_full_store_ms=%.1f%n",old.size(),bytes.length,oldNanos/1e6,newNanos/1e6);
        var transparent=new java.awt.image.BufferedImage(600,400,java.awt.image.BufferedImage.TYPE_INT_ARGB);transparent.setRGB(0,0,0x80112233);
        input.reset();javax.imageio.ImageIO.write(transparent,"png",input);var alpha=store.store(input.toByteArray());
        assertThat(alpha.storedMediaType()).isEqualTo("image/png");assertThat(javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(store.read(alpha.originalKey()))).getRGB(0,0)).isEqualTo(0x80112233);
    }
    @Test void readsLocalFilesBeforeOssAndCachesRemoteBytes(@TempDir java.nio.file.Path directory)throws Exception {
        var store=new LocalCatalogImageStore(directory.toString());var image=store.store(ONE_PIXEL_WEBP);
        var objects=org.mockito.Mockito.mock(com.jiugeng.erp.objectstorage.PrivateObjectStorage.class);store.configureStorage(objects);
        store.read(image.originalKey());store.read(image.originalKey());org.mockito.Mockito.verifyNoInteractions(objects);
        Files.delete(directory.resolve(image.thumbnailKey()));
        org.mockito.Mockito.when(objects.read("catalog-images",image.thumbnailKey())).thenReturn(java.util.Optional.of(new byte[]{1,2,3}));
        assertThat(store.read(image.thumbnailKey())).containsExactly(1,2,3);store.read(image.thumbnailKey());org.mockito.Mockito.verify(objects,org.mockito.Mockito.times(1)).read("catalog-images",image.thumbnailKey());
        store.delete(image.thumbnailKey());org.mockito.Mockito.when(objects.read("catalog-images",image.thumbnailKey())).thenReturn(java.util.Optional.empty());
        assertThatThrownBy(()->store.read(image.thumbnailKey())).isInstanceOf(java.io.IOException.class);
    }
    @Test void remoteReadCacheSurvivesRestartAndEvictsOnlyCachedCopies(@TempDir java.nio.file.Path directory)throws Exception {
        var store=new LocalCatalogImageStore(directory.toString());var objects=org.mockito.Mockito.mock(com.jiugeng.erp.objectstorage.PrivateObjectStorage.class);store.configureStorage(objects);
        String key=java.util.UUID.randomUUID()+"-thumbnail.png";
        org.mockito.Mockito.when(objects.read("catalog-images",key)).thenReturn(java.util.Optional.of(new byte[]{1,2,3}));
        store.read(key);
        var restarted=new LocalCatalogImageStore(directory.toString());restarted.configureStorage(objects);assertThat(restarted.read(key)).containsExactly(1,2,3);
        org.mockito.Mockito.verify(objects,org.mockito.Mockito.times(1)).read("catalog-images",key);
        var local=restarted.store(ONE_PIXEL_WEBP);restarted.diskCacheLimit(4);
        String another=java.util.UUID.randomUUID()+"-thumbnail.png";
        org.mockito.Mockito.when(objects.read("catalog-images",another)).thenReturn(java.util.Optional.of(new byte[]{4,5,6}));restarted.read(another);
        assertThat(Files.exists(directory.resolve("read-cache").resolve(key))).isFalse();assertThat(Files.exists(directory.resolve(local.originalKey()))).isTrue();
    }
    @Test void waitsForBothWritesBeforeCleaningFailure(@TempDir java.nio.file.Path directory)throws Exception {
        var store=new LocalCatalogImageStore(directory.toString());var objects=org.mockito.Mockito.mock(com.jiugeng.erp.objectstorage.PrivateObjectStorage.class);
        var finished=new java.util.concurrent.atomic.AtomicBoolean();
        org.mockito.Mockito.doAnswer(call->{String key=call.getArgument(1);if(key.contains("original"))throw new java.io.IOException("synthetic failure");Thread.sleep(30);finished.set(true);return null;}).when(objects).put(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.any());
        org.mockito.Mockito.doAnswer(call->{assertThat(finished.get()).isTrue();return null;}).when(objects).delete(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.anyString());
        store.configureStorage(objects);assertThatThrownBy(()->store.store(ONE_PIXEL_WEBP)).isInstanceOf(java.io.IOException.class);
        org.mockito.Mockito.verify(objects,org.mockito.Mockito.times(2)).delete(org.mockito.ArgumentMatchers.eq("catalog-images"),org.mockito.ArgumentMatchers.anyString());
        try(var files=Files.list(directory)){assertThat(files.filter(Files::isRegularFile).count()).isZero();}
    }
}
