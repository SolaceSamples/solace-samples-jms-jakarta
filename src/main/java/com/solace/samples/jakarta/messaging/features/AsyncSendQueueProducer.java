/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

/**
 *  Solace Jakarta Messaging Examples: AsyncSendQueueProducer
 */

package com.solace.samples.jakarta.messaging.features;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import jakarta.jms.CompletionListener;
import jakarta.jms.Connection;
import jakarta.jms.DeliveryMode;
import jakarta.jms.JMSException;
import jakarta.jms.Message;
import jakarta.jms.MessageProducer;
import jakarta.jms.Queue;
import jakarta.jms.Session;
import jakarta.jms.TextMessage;

import com.solacesystems.jms.SolConnectionFactory;
import com.solacesystems.jms.SolJmsUtility;

/**
 * Sends persistent messages to a queue asynchronously using Solace Jakarta Messaging API implementation.
 *
 * The send does not wait for the router, a CompletionListener is called when the message is
 * acknowledged or has failed.
 *
 * The queue used for messages is created on the message broker.
 */
public class AsyncSendQueueProducer {

    final String QUEUE_NAME = "Q/tutorial";
    final int MESSAGE_COUNT = 5;

    public void run(String... args) throws Exception {

        String[] split = args[1].split("@");

        String host = args[0];
        String vpnName = split[1];
        String username = split[0];
        String password = args[2];

        System.out.printf("AsyncSendQueueProducer is connecting to Solace messaging at %s...%n", host);

        // Programmatically create the connection factory using default settings
        SolConnectionFactory connectionFactory = SolJmsUtility.createConnectionFactory();
        connectionFactory.setHost(host);
        connectionFactory.setVPN(vpnName);
        connectionFactory.setUsername(username);
        connectionFactory.setPassword(password);

        // Enables persistent queues or topic endpoints to be created dynamically
        // on the router, used when Session.createQueue() is called below
        connectionFactory.setDynamicDurables(true);

        // Optionally set the publisher window size, the maximum number of messages
        // that can be sent but not yet acknowledged by the router (default 255)
        // connectionFactory.setSendADWindowSize(50);

        // Create connection to the Solace router
        Connection connection = connectionFactory.createConnection();

        // Create a non-transacted, auto ACK session.
        Session session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);

        System.out.printf("Connected to the Solace Message VPN '%s' with client username '%s'.%n", vpnName,
                username);

        // Create the queue programmatically and the corresponding router resource
        // will also be created dynamically because DynamicDurables is enabled.
        Queue queue = session.createQueue(QUEUE_NAME);

        // Create the message producer for the created queue
        MessageProducer messageProducer = session.createProducer(queue);
        messageProducer.setDeliveryMode(DeliveryMode.PERSISTENT);

        // Latch used to wait for all the messages to be acknowledged
        final CountDownLatch latch = new CountDownLatch(MESSAGE_COUNT);

        // Create the listener that is called when a message is acknowledged or has failed
        CompletionListener completionListener = new CompletionListener() {
            @Override
            public void onCompletion(Message msg) {
                System.out.printf("Message '%s' was acknowledged by the broker.%n", getText(msg));
                latch.countDown();
            }

            @Override
            public void onException(Message msg, Exception exception) {
                System.out.printf("Message '%s' failed: %s%n", getText(msg), exception);
                latch.countDown();
            }
        };

        for (int i = 1; i <= MESSAGE_COUNT; i++) {
            // Create a text message.
            TextMessage message = session.createTextMessage("Hello world Queues! #" + i);

            System.out.printf("Sending message '%s' to queue '%s'...%n", message.getText(), queue.toString());

            // Send the message asynchronously
            // NOTE: only useful for persistent messages in a non-transacted session, the only
            // case where a regular send waits for the router to acknowledge the message.
            // NOTE: send() can still block when the publisher window is full
            messageProducer.send(queue, message, completionListener);
        }

        // Wait for all the messages to be acknowledged before closing
        if (!latch.await(10, TimeUnit.SECONDS)) {
            System.out.println("Timed out waiting for the broker to acknowledge the messages.");
        }

        System.out.println("Exiting...");

        // Close everything in the order reversed from the opening order
        messageProducer.close();
        session.close();
        connection.close();
    }

    // Returns the text of a message, for printing
    private static String getText(Message message) {
        try {
            return ((TextMessage) message).getText();
        } catch (JMSException e) {
            return "?";
        }
    }

    public static void main(String... args) throws Exception {
        if (args.length != 3 || args[1].split("@").length != 2) {
            System.out.println(
                    "Usage: AsyncSendQueueProducer <host:port> <client-username@message-vpn> <client-password>");
            System.out.println();
            System.exit(-1);
        }
        if (args[1].split("@")[0].isEmpty()) {
            System.out.println("No client-username entered");
            System.out.println();
            System.exit(-1);
        }
        if (args[1].split("@")[1].isEmpty()) {
            System.out.println("No message-vpn entered");
            System.out.println();
            System.exit(-1);
        }
        new AsyncSendQueueProducer().run(args);
    }
}
