package com.ipn.escom.fintech.transaction;

import com.google.api.core.ApiFuture;
import com.google.cloud.pubsub.v1.AckReplyConsumer;
import com.google.cloud.pubsub.v1.MessageReceiver;
import com.google.cloud.pubsub.v1.Publisher;
import com.google.cloud.pubsub.v1.Subscriber;
import com.google.protobuf.ByteString;
import com.google.pubsub.v1.ProjectSubscriptionName;
import com.google.pubsub.v1.PubsubMessage;
import com.google.pubsub.v1.TopicName;
import com.ipn.escom.fintech.common.http.JsonUtils;
import com.ipn.escom.fintech.common.model.Transaction;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

public class GcpPubSubTransactionQueue implements TransactionQueue {

    private final String projectId;
    private final String topicId;
    private final String subscriptionId;
    
    private final BlockingQueue<Transaction> localBuffer = new LinkedBlockingQueue<>();

    public GcpPubSubTransactionQueue(String projectId, String topicId, String subscriptionId) {
        this.projectId = projectId;
        this.topicId = topicId;
        this.subscriptionId = subscriptionId;
        
        if (subscriptionId != null && !subscriptionId.isEmpty()) {
            startSubscriber();
        }
    }

    @Override
    public void publish(Transaction transaction) {
        TopicName topicName = TopicName.of(projectId, topicId);
        Publisher publisher = null;
        try {
            publisher = Publisher.newBuilder(topicName).build();
            String json = JsonUtils.toJson(transaction);
            ByteString data = ByteString.copyFromUtf8(json);

            PubsubMessage pubsubMessage = PubsubMessage.newBuilder()
                    .setData(data)
                    .build();

            ApiFuture<String> messageIdFuture = publisher.publish(pubsubMessage);
            messageIdFuture.get(); 
        } catch (Exception e) {
            throw new RuntimeException("Error publishing to Pub/Sub", e);
        } finally {
            if (publisher != null) {
                try {
                    publisher.shutdown();
                    publisher.awaitTermination(1, TimeUnit.MINUTES);
                } catch (Exception e) { e.printStackTrace(); }
            }
        }
    }

    private void startSubscriber() {
        ProjectSubscriptionName subscriptionName = ProjectSubscriptionName.of(projectId, subscriptionId);

        MessageReceiver receiver = (PubsubMessage message, AckReplyConsumer consumer) -> {
            try {
                String json = message.getData().toStringUtf8();
                Transaction tx = JsonUtils.fromJson(json, Transaction.class);
                localBuffer.put(tx);
                consumer.ack();
            } catch (Exception e) {
                consumer.nack();
                e.printStackTrace();
            }
        };

        new Thread(() -> {
            Subscriber subscriber = null;
            try {
                subscriber = Subscriber.newBuilder(subscriptionName, receiver).build();
                subscriber.startAsync().awaitRunning();
                subscriber.awaitTerminated();
            } catch (Exception e) {
                e.printStackTrace();
            } finally {
                if (subscriber != null) subscriber.stopAsync();
            }
        }).start();
    }

    @Override
    public Transaction take() throws InterruptedException {
        return localBuffer.take();
    }
}
