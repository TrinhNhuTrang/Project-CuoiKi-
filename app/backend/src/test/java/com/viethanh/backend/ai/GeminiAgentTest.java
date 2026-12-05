package com.viethanh.backend.ai;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import com.sun.net.httpserver.HttpServer;
import com.viethanh.backend.diadiem.DiaDiem;
import tools.jackson.databind.json.JsonMapper;
class GeminiAgentTest {
    @Test void executesGroundedToolAndPreservesSignedContent()throws Exception{
        var json=JsonMapper.builder().build();var calls=new AtomicInteger();var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var errors=new java.util.concurrent.ConcurrentLinkedQueue<Throwable>();
        server.createContext("/models/agent:generateContent",exchange->{
            String output;
            try{
                var input=json.readTree(exchange.getRequestBody());int call=calls.incrementAndGet();
                if(call==1){assertTrue(input.has("tools"));output=json.writeValueAsString(Map.of("candidates",List.of(Map.of("content",Map.of("role","model","parts",List.of(Map.of("functionCall",Map.of("name","getPlaceDetail","args",Map.of("placeId",7)),"thoughtSignature","opaque-provider-signature")))))));}
                else if(call==2){
                    var contents=input.path("contents");assertEquals("opaque-provider-signature",contents.path(1).path("parts").path(0).path("thoughtSignature").asText());
                    assertEquals(7,contents.path(2).path("parts").path(0).path("functionResponse").path("response").path("result").path("id").asInt());
                    assertFalse(input.has("tools"));
                    assertTrue(input.has("generationConfig"));
                    String answer=json.writeValueAsString(Map.of("status","ANSWER","reply","Bạn có thể tham quan Tràng An.","placeIds",List.of(7),"topic","PLACES","itinerary",nullValue()));
                    output=json.writeValueAsString(Map.of("candidates",List.of(Map.of("finishReason","STOP","content",Map.of("role","model","parts",List.of(Map.of("text",answer)))))));
                }else throw new AssertionError("Không được gọi Gemini trung gian rồi bỏ câu trả lời");
            }catch(Throwable e){errors.add(e);output="{}";}
            byte[] bytes=output.getBytes(StandardCharsets.UTF_8);exchange.sendResponseHeaders(200,bytes.length);try(var out=exchange.getResponseBody()){out.write(bytes);}
        });
        server.start();
        try{
            var client=new GeminiClient(json,"fixture-key","agent",HttpClient.newHttpClient(),URI.create("http://127.0.0.1:"+server.getAddress().getPort()+"/"),true);
            var place=new DiaDiem(7,"Tràng An","Ninh Bình",1,"Ninh Bình",1,"Thiên nhiên","Tham quan hang động",null,null,null,null);
            var result=client.answer(new ChatRequest("Gợi ý Tràng An",List.of(),null),List.of(place));
            assertTrue(errors.isEmpty(),()->errors.toString());assertEquals(2,calls.get());assertEquals(List.of(7),result.placeIds());
        }finally{server.stop(0);}
    }
    @Test void greetingUsesGeminiOnceWithoutDatabaseToolCall() throws Exception {
        var json=JsonMapper.builder().build();var calls=new AtomicInteger();var errors=new java.util.concurrent.ConcurrentLinkedQueue<Throwable>();
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/models/agent:generateContent",exchange->{
            calls.incrementAndGet();String output;
            try {
                var input=json.readTree(exchange.getRequestBody());assertFalse(input.has("tools"));
                String answer=json.writeValueAsString(Map.of("status","ANSWER","reply","Chào bạn từ Gemini.","placeIds",List.of(),"topic","GENERAL","itinerary",nullValue()));
                output=json.writeValueAsString(Map.of("candidates",List.of(Map.of("finishReason","STOP","content",Map.of("role","model","parts",List.of(Map.of("text",answer)))))));
            } catch(Throwable e){errors.add(e);output="{}";}
            byte[] bytes=output.getBytes(StandardCharsets.UTF_8);exchange.sendResponseHeaders(200,bytes.length);try(var out=exchange.getResponseBody()){out.write(bytes);}
        });server.start();
        try {
            var client=new GeminiClient(json,"fixture-key","agent",HttpClient.newHttpClient(),URI.create("http://127.0.0.1:"+server.getAddress().getPort()+"/"),true);
            var result=client.answer(new ChatRequest("Xin chào bạn!",List.of(),null),List.of());
            assertEquals("Chào bạn từ Gemini.",result.reply());assertTrue(errors.isEmpty(),()->errors.toString());assertEquals(1,calls.get());
        } finally {server.stop(0);}
    }
    private Object nullValue(){return tools.jackson.databind.node.NullNode.getInstance();}
}
