package br.com.widgetbridge.android;

import android.net.Uri;
import android.util.Base64;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.HttpsURLConnection;

final class LinkInvitation {
    static final String HOST="widgetbridge-link.yanfclaudio2002.workers.dev";
    static final String AAD="widgetbridge-invite-v1";
    static final class Expired extends Exception {}

    static String secret(Uri uri) {
        if (uri==null || !"https".equals(uri.getScheme()) || !HOST.equals(uri.getHost()) ||
            !HOST.equals(uri.getEncodedAuthority()) || !"/conectar".equals(uri.getEncodedPath()) ||
            uri.getEncodedQuery()!=null) return null;
        String key=uri.getEncodedFragment();
        return key!=null && (key.matches("[a-f0-9]{64}") ||
            key.matches("[A-Za-z0-9_-]{16,360}\\.[a-f0-9]{64}")) ? key:null;
    }
    private static String origin(String encoded) throws Exception {
        String s=new String(Base64.decode(encoded,Base64.URL_SAFE|Base64.NO_WRAP),StandardCharsets.US_ASCII);
        if(!s.matches("https://[a-z0-9.-]+") || !Pairing.validEndpoint(s+"/v1/widget")) {
            throw new java.io.IOException("Invalid invitation origin");
        }
        return s;
    }
    private static byte[] hex(String src) {
        byte[] output=new byte[src.length()/2];
        for(int i=0;i<output.length;i++) output[i]=(byte)Integer.parseInt(src.substring(i*2,i*2+2),16);
        return output;
    }
    static Pairing redeem(String fragment) throws Exception {
        if(fragment==null) throw new Expired();
        String ownerOrigin=null;
        String secret=fragment;
        int split=fragment.indexOf('.');
        if(split>=0) {
            ownerOrigin=origin(fragment.substring(0,split));
            secret=fragment.substring(split+1);
        }
        if(!secret.matches("[a-f0-9]{64}")) throw new Expired();
        String redeemUrl=ownerOrigin==null?"https://"+HOST+"/v1/redeem":ownerOrigin+"/v1/pair/redeem";
        HttpsURLConnection conn=(HttpsURLConnection)new URL(redeemUrl).openConnection();
        try {
            conn.setRequestMethod("POST");conn.setDoOutput(true);conn.setUseCaches(false);
            conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(6500);conn.setReadTimeout(11000);
            conn.setRequestProperty("Content-Type","application/json");
            conn.setRequestProperty("Accept","application/json");
            String body=new JSONObject().put("code",secret).toString();
            try(OutputStream out=conn.getOutputStream()) { out.write(body.getBytes(StandardCharsets.US_ASCII)); }
            int status=conn.getResponseCode();
            if(status==404 || status==410) throw new Expired();
            if(status!=200) throw new java.io.IOException("Redeem failed");
            String raw;
            try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                byte[] b=new byte[1024];
                for(int n;(n=in.read(b))!=-1;) {
                    if(out.size()+n>2048) throw new java.io.IOException("Invite too large");
                    out.write(b,0,n);
                }
                raw=new String(out.toByteArray(),StandardCharsets.UTF_8);
            }
            JSONObject j=new JSONObject(raw);
            byte[] iv=Base64.decode(j.getString("iv"),Base64.URL_SAFE|Base64.NO_WRAP);
            byte[] bodyBytes=Base64.decode(j.getString("box"),Base64.URL_SAFE|Base64.NO_WRAP);
            if(iv.length!=12 || bodyBytes.length>1000) throw new java.io.IOException("Wrong invite size");
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,new SecretKeySpec(hex(secret),"AES"),new GCMParameterSpec(128,iv));
            cipher.updateAAD(AAD.getBytes(StandardCharsets.US_ASCII));
            Pairing pair=Pairing.parse(new String(cipher.doFinal(bodyBytes),StandardCharsets.UTF_8),"");
            if(pair==null || (ownerOrigin!=null && !pair.endpoint.equals(ownerOrigin+"/v1/widget")))
                throw new java.io.IOException("Invalid pairing payload");
            return pair;
        } finally {conn.disconnect();}
    }
}
