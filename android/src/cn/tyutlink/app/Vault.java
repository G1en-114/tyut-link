package cn.tyutlink.app;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONArray;

final class Vault {
  enum Account {
    VPN("校园 VPN"), ACADEMIC("教学管理平台"), CAS("智慧校园");
    final String title;
    Account(String title){this.title=title;}
    String alias(){return "cn.tyutlink.account."+name();}
  }
  static final class Credentials{
    final String user, password;
    Credentials(String user,String password){this.user=user;this.password=password;}
  }
  private static KeyStore store() throws Exception {
    KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);return ks;
  }
  static void save(Context ctx,Account account, Credentials credentials) throws Exception {
    String alias=account.alias();
    SecretKey key=(SecretKey)store().getKey(alias,null);
    if(key==null){
      KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
      gen.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
        .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
      key=gen.generateKey();
    }
    Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(Cipher.ENCRYPT_MODE,key);
    cipher.updateAAD(alias.getBytes(StandardCharsets.UTF_8));
    byte[] blob=cipher.doFinal(new JSONArray().put(credentials.user).put(credentials.password).toString().getBytes(StandardCharsets.UTF_8));
    String encoded=Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+"."+Base64.encodeToString(blob,Base64.NO_WRAP);
    ctx.getSharedPreferences("vault",0).edit().putString(alias,encoded).apply();
  }
  static Credentials load(Context ctx,Account account)throws Exception{
    String alias=account.alias(),encoded=ctx.getSharedPreferences("vault",0).getString(alias,null);
    if(encoded==null)return null;
    String[] chunks=encoded.split("\\.");
    Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(Cipher.DECRYPT_MODE,store().getKey(alias,null),new GCMParameterSpec(128,Base64.decode(chunks[0],Base64.NO_WRAP)));
    cipher.updateAAD(alias.getBytes(StandardCharsets.UTF_8));
    byte[] clear=cipher.doFinal(Base64.decode(chunks[1],Base64.NO_WRAP));
    JSONArray pair=new JSONArray(new String(clear,StandardCharsets.UTF_8));
    return new Credentials(pair.getString(0),pair.getString(1));
  }
  static void clear(Context ctx,Account account)throws Exception{
    String alias=account.alias();
    store().deleteEntry(alias);
    ctx.getSharedPreferences("vault",0).edit().remove(alias).apply();
  }
}
