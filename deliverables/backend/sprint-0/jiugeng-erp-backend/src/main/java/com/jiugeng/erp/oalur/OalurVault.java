package com.jiugeng.erp.oalur;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component @Profile("!mock")
final class OalurVault {
    private volatile SecretKeySpec key;
    private final Path file;
    private final boolean external;
    private final boolean invalid;
    private final ObjectMapper json;
    private final SecureRandom random=new SecureRandom();
    OalurVault(String path,ObjectMapper json){
        this(path,json,System.getProperty("user.home")+"/.jiugeng/development-files");
    }

    @org.springframework.beans.factory.annotation.Autowired
    OalurVault(@Value("${erp.oalur.key-file:}") String path,ObjectMapper json,
               @Value("${app.development.storage-dir:${user.home}/.jiugeng/development-files}") String directory){
        this.json=json;
        external=!path.isBlank();
        file=external?Path.of(path):Path.of(directory).toAbsolutePath().normalize()
            .resolveSibling(".oalur-private").resolve("vault.key");
        boolean failed=false;
        try{
            if(!external && Files.exists(file.getParent(),LinkOption.NOFOLLOW_LINKS))checkDirectory();
            if(external || !Files.notExists(file,LinkOption.NOFOLLOW_LINKS))key=readKey();
        }catch(IOException|SecurityException error){
            if(external)throw new IllegalStateException("鸥鹭密钥文件需为仅所有者可读的 32 字节文件");
            failed=true;
        }
        invalid=failed;
    }
    private void checkDirectory() throws IOException {
        Path dir=file.getParent();
        if(!Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS)
            ||!Files.getPosixFilePermissions(dir).equals(PosixFilePermissions.fromString("rwx------")))
            throw new IOException();
    }
    private SecretKeySpec readKey() throws IOException {
        if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)!=32
            ||Files.getPosixFilePermissions(file).stream().anyMatch(p->!p.name().startsWith("OWNER_")))
            throw new IOException();
        try(var in=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)){
            byte[] bytes=in.readNBytes(33);
            try{
                if(bytes.length!=32)throw new IOException();
                return new SecretKeySpec(bytes,"AES");
            }finally{Arrays.fill(bytes,(byte)0);}
        }
    }
    String state(boolean hasBinding){
        if(ready())return external?"EXTERNAL":"MANAGED";
        return hasBinding||invalid?"RESTORE":"NEW";
    }
    // Never accept key bytes or a path from the browser. Publish a complete file without replacing a key.
    synchronized void initialize() throws IOException {
        if(external||invalid||ready())throw new IOException();
        Path dir=file.getParent();
        try{Files.createDirectory(dir,PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));}
        catch(FileAlreadyExistsException exists){ /* check the existing directory before use */ }
        checkDirectory();
        Path temp=Files.createTempFile(dir,".init-",".tmp",
            PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        byte[] bytes=new byte[32];
        try{
            random.nextBytes(bytes);
            Files.write(temp,bytes,StandardOpenOption.WRITE,StandardOpenOption.SYNC,LinkOption.NOFOLLOW_LINKS);
            Files.createLink(file,temp);
            key=readKey();
        }finally{
            Arrays.fill(bytes,(byte)0);
            Files.deleteIfExists(temp);
        }
    }
    boolean ready(){return key!=null;}
    private Cipher cipher(int mode,byte[] iv,String purpose)throws Exception{
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode,key,new GCMParameterSpec(128,iv));
        cipher.updateAAD(purpose.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return cipher;
    }
    String seal(OalurChannel.Login login){return encrypt(login,"jiugeng/oalur/bearer/v1");}
    String sealApplication(OalurChannel.Application app){return encrypt(app,"jiugeng/oalur/api/v1");}
    private String encrypt(Object dataToSeal,String purpose){
        try{
            byte[] iv=new byte[12];random.nextBytes(iv);
            byte[] data=cipher(Cipher.ENCRYPT_MODE,iv,purpose).doFinal(json.writeValueAsBytes(dataToSeal));
            return Base64.getEncoder().encodeToString(iv)+"."+Base64.getEncoder().encodeToString(data);
        }catch(Exception e){throw new IllegalStateException("鸥鹭账户加密失败");}
    }
    private byte[] decrypt(String sealed,String purpose){
        try{
            int pos=sealed.indexOf('.');
            byte[] iv=Base64.getDecoder().decode(sealed.substring(0,pos));
            byte[] encrypted=Base64.getDecoder().decode(sealed.substring(pos+1));
            return cipher(Cipher.DECRYPT_MODE,iv,purpose).doFinal(encrypted);
        }catch(Exception e){throw new OalurChannel.Halt(OalurChannel.Failure.SESSION);}
    }
    OalurChannel.Login open(String sealed){
        try{return json.readValue(decrypt(sealed,"jiugeng/oalur/bearer/v1"),OalurChannel.Login.class);}
        catch(Exception e){throw new OalurChannel.Halt(OalurChannel.Failure.SESSION);}
    }
    OalurChannel.Application application(String sealed){
        try{
            var app=json.readValue(decrypt(sealed,"jiugeng/oalur/api/v1"),OalurChannel.Application.class);
            if(app.appId()==null||!app.appId().matches("[A-Za-z0-9_-]{6,128}")||
                app.secret()==null||app.secret().isBlank())throw new IllegalArgumentException();
            return app;
        }catch(Exception e){throw new OalurChannel.Halt(OalurChannel.Failure.SESSION);}
    }
}
