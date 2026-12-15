package com.speakingcoach;

import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.Flow;
import java.io.ByteArrayOutputStream;

/** Bounds upstream memory use without trusting Content-Length. */
final class LimitedBodySubscriber implements HttpResponse.BodySubscriber<byte[]> {
    private final CompletableFuture<byte[]> result=new CompletableFuture<>();
    private final ByteArrayOutputStream bytes=new ByteArrayOutputStream();
    private Flow.Subscription subscription;
    public CompletionStage<byte[]> getBody() {return result;}
    public void onSubscribe(Flow.Subscription subscription) {this.subscription=subscription;subscription.request(1);}
    public void onNext(List<ByteBuffer> buffers) {
        for(var buffer:buffers) {
            if(buffer.remaining()>1_000_000-bytes.size()) {
                subscription.cancel();result.completeExceptionally(new java.io.IOException("Response too large"));return;
            }
            byte[] block=new byte[buffer.remaining()];buffer.get(block);bytes.writeBytes(block);
        }
        subscription.request(1);
    }
    public void onError(Throwable error) {result.completeExceptionally(error);}
    public void onComplete() {result.complete(bytes.toByteArray());}
}
