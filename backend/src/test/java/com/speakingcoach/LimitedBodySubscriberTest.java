package com.speakingcoach;
import org.junit.jupiter.api.Test;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.Flow;
import static org.junit.jupiter.api.Assertions.*;
class LimitedBodySubscriberTest {
 static class Subscription implements Flow.Subscription {
  boolean cancelled;
  public void request(long count) {}
  public void cancel() {cancelled=true;}
 }
 @Test void cancelsOversizedResponseBeforeStoringIt() {
  var subscriber=new LimitedBodySubscriber();var subscription=new Subscription();subscriber.onSubscribe(subscription);
  subscriber.onNext(List.of(ByteBuffer.allocate(1_000_001)));
  assertTrue(subscription.cancelled);assertTrue(subscriber.getBody().toCompletableFuture().isCompletedExceptionally());
 }
 @Test void acceptsBoundedChunkedResponse()throws Exception {
  var subscriber=new LimitedBodySubscriber();subscriber.onSubscribe(new Subscription());
  subscriber.onNext(List.of(ByteBuffer.wrap(new byte[]{1,2}),ByteBuffer.wrap(new byte[]{3})));subscriber.onComplete();
  assertArrayEquals(new byte[]{1,2,3},subscriber.getBody().toCompletableFuture().get());
 }
}
