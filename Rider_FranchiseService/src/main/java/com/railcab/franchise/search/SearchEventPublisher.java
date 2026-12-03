package com.railcab.franchise.search;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.connection.RedisStreamCommands.TrimOptions;
import org.springframework.data.redis.connection.RedisStreamCommands.XAddOptions;
import org.springframework.stereotype.Component;
import java.util.Map;

/** The same INDEX/DELETE Redis Stream contract consumed for UAM entities. Failures retain the source outbox work. */
@Component
public class SearchEventPublisher {
 private final StringRedisTemplate redis;
 private final ObjectMapper json;
 private final String stream;
 public SearchEventPublisher(StringRedisTemplate redis,ObjectMapper json,
   @Value("${railcab.search.stream.name:railcab:search:index-stream}") String stream){this.redis=redis;this.json=json;this.stream=stream;}
 public void index(String model,String key,Map<String,Object> payload){
  try{send(Map.of("operation","INDEX","model",model,"modelKey",key,"payload",json.writeValueAsString(payload)));}
  catch(com.fasterxml.jackson.core.JsonProcessingException e){throw new IllegalArgumentException("Invalid franchise index payload",e);}
 }
 public void delete(String model,String key){send(Map.of("operation","DELETE","model",model,"modelKey",key));}
 private void send(Map<String,String> fields){
  var id=redis.<String,String>opsForStream().add(stream,fields,XAddOptions.trim(TrimOptions.maxLen(100000).approximate()));
  if(id==null)throw new IllegalStateException("Search stream did not accept the event");
 }
}
