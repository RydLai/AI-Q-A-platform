package com.yupi.yudada.service;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.BusinessException;
import lombok.Data;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
@Component
public class SearchCursorCodec {
    @Value("${search.cursor-secret:}") private String configuredSecret;
    private byte[] secret=new byte[32];
    private final ObjectMapper mapper=new ObjectMapper();
    public SearchCursorCodec(){new SecureRandom().nextBytes(secret);}
    @javax.annotation.PostConstruct void configure(){if(configuredSecret!=null && !configuredSecret.isEmpty()){if(configuredSecret.length()<32)throw new IllegalArgumentException("SEARCH_CURSOR_SECRET requires 32 characters");secret=configuredSecret.getBytes(StandardCharsets.UTF_8);}}
    @Data public static class State {private String pit;private String fingerprint;private Object[] after;private long expiresAt;}
    public String fingerprint(String text,String scope,int size) {
        try{return Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest((text+"\n"+scope+"\n"+size).getBytes(StandardCharsets.UTF_8)));}
        catch(Exception error){throw new IllegalStateException(error);}
    }
    private byte[] sign(String text)throws Exception {Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(secret,"HmacSHA256"));return mac.doFinal(text.getBytes(StandardCharsets.UTF_8));}
    public String encode(State state) {
        try{String payload=Base64.getUrlEncoder().withoutPadding().encodeToString(mapper.writeValueAsBytes(state));return payload+"."+Base64.getUrlEncoder().withoutPadding().encodeToString(sign(payload));}
        catch(Exception error){throw new IllegalStateException(error);}
    }
    public State decode(String token,String expected,boolean allowExpired) {
        try {
            if(token==null || token.length()>20000)throw new IllegalArgumentException();String[] pieces=token.split("\\.");
            if(pieces.length!=2 || !MessageDigest.isEqual(sign(pieces[0]),Base64.getUrlDecoder().decode(pieces[1])))throw new IllegalArgumentException();
            State state=mapper.readValue(Base64.getUrlDecoder().decode(pieces[0]),State.class);
            if(state.getPit()==null || state.getPit().length()>12000 || (!allowExpired && state.getExpiresAt()<System.currentTimeMillis())
                    || (expected!=null && !expected.equals(state.getFingerprint())) || state.getAfter()==null || state.getAfter().length>4)throw new IllegalArgumentException();
            return state;
        }catch(Exception error){throw new BusinessException(ErrorCode.PARAMS_ERROR,"搜索游标已失效，请重新搜索");}
    }
}
