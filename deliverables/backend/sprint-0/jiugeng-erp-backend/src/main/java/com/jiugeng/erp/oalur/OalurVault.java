package com.jiugeng.erp.oalur;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.security.SecureRandom;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component @Profile("!mock")
final class OalurVault {
    private final SecretKeySpec key;
    private final ObjectMapper json;
    private final SecureRandom random=new SecureRandom();
    OalurVault(@Value("${erp.oalur.key-file:}") String path,ObjectMapper json){
        this.json=json;
        SecretKeySpec secret=null;
        if(!path.isBlank()){
            try{
                Path file=Path.of(path);
                if(Files.getPosixFilePermissions(file).stream().anyMatch(p->!p.name().startsWith("OWNER_")))
                    throw new IllegalArgumentException();
                byte[] k=Files.readAllBytes(file);
                if(k.length!=32)throw new IllegalArgumentException();
                secret=new SecretKeySpec(k,"AES");
                Arrays.fill(k,(byte)0);
            }catch(Exception e){throw new IllegalStateException("鸥鹭密钥文件需为仅所有者可读的 32 字节文件");}
        }
        key=secret;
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
