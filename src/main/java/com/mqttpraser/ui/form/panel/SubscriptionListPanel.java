package com.mqttpraser.ui.form.panel;

import com.mqttpraser.mqtt.ConnectionStatus;
import com.mqttpraser.mqtt.MqttMessage;
import com.mqttpraser.mqtt.ReceivedMqttMessage;
import com.mqttpraser.mqtt.Subscription;
import com.mqttpraser.scripting.DecodedMqttMessage;
import com.mqttpraser.ui.component.SubscriptionItem;
import com.mqttpraser.ui.event.InstanceEventAdapter;
import lombok.Getter;
import org.jdesktop.swingx.VerticalLayout;

import javax.swing.*;
import java.util.ArrayList;
import java.util.List;

/**
 * @author ptma
 */
public class SubscriptionListPanel extends JScrollPane {

    @Getter
    private final MqttInstance mqttInstance;
    @Getter
    private final List<SubscriptionItem> subscriptions;

    private JPanel containerPanel;

    public SubscriptionListPanel(final MqttInstance mqttInstance) {
        super();
        this.mqttInstance = mqttInstance;
        this.subscriptions = new ArrayList<>();
        initComponents();
        initEventListeners();
    }

    private void initComponents() {
        setHorizontalScrollBarPolicy(HORIZONTAL_SCROLLBAR_NEVER);
        getVerticalScrollBar().setUnitIncrement(30);
        containerPanel = new JPanel();
        containerPanel.setLayout(new VerticalLayout(0));
        containerPanel.setBackground(UIManager.getColor("Table.background"));
        setViewportView(containerPanel);
    }

    private void initEventListeners() {
        mqttInstance.addEventListener(new InstanceEventAdapter() {

            @Override
            public void onSubscribe(Subscription subscription) {
                updateOnSubscribe(subscription);
            }

            @Override
            public void onUnsubscribe(Subscription subscription, boolean closable) {
                updateOnUnsubscribe(subscription, closable);
            }

            @Override
            public void onMessage(MqttMessage message, MqttMessage parent) {
                onMessageReceived(message);
            }

            @Override
            public void onMessageRemoved(MqttMessage message) {
                if (message instanceof ReceivedMqttMessage && !(message instanceof DecodedMqttMessage)) {
                    for (SubscriptionItem item : subscriptions) {
                        if (item.hasSubscription(((ReceivedMqttMessage) message).getSubscription())) {
                            item.decrementMessageCount();
                            break;
                        }
                    }
                }
            }
        });
    }

    private void onMessageReceived(MqttMessage message) {
        SwingUtilities.invokeLater(() -> {
            if (message instanceof ReceivedMqttMessage) {
                for (SubscriptionItem item : subscriptions) {
                    if (item.hasSubscription(((ReceivedMqttMessage) message).getSubscription())) {
                        item.updateMessageCounter();
                        return;
                    }
                }
            }
        });
    }

    public void onConnectionChanged(ConnectionStatus status) {
        SwingUtilities.invokeLater(() -> {
            if (status == ConnectionStatus.CONNECTING || status == ConnectionStatus.DISCONNECTING) {
                return;
            }
            boolean connected = status.equals(ConnectionStatus.CONNECTED);
            if (!connected) {
                // Connection lost, disable all subscriptions
                for (SubscriptionItem listItem : subscriptions) {
                    listItem.setSubscribed(false);
                }
            } else {
                for (SubscriptionItem listItem : subscriptions) {
                    if (!listItem.isSubscribed()) {
                        listItem.resubscribe();
                    }
                }
            }
        });
    }

    private void updateOnSubscribe(Subscription subscription) {
        SwingUtilities.invokeLater(() -> {
            // 订阅条目是否已存在
            for (SubscriptionItem item : subscriptions) {
                if (item.hasTopic(subscription.getTopic())) {
                    item.setSubscribed(true);
                    containerPanel.revalidate();
                    containerPanel.repaint();
                    return;
                }
            }
            SubscriptionItem newItem = new SubscriptionItem(mqttInstance, subscription);
            containerPanel.add(newItem);
            subscriptions.add(newItem);
            containerPanel.revalidate();
            containerPanel.repaint();
        });
    }

    private void updateOnUnsubscribe(Subscription subscription, boolean closable) {
        SwingUtilities.invokeLater(() -> {
            subscriptions.stream()
                .filter(item -> item.hasSubscription(subscription))
                .findFirst()
                .ifPresent(item -> {
                    if (item.isSubscribed()) {
                        mqttInstance.unsubscribe(subscription, (success) -> {
                            if (success) {
                                if (closable) {
                                    removeItem(item);
                                } else {
                                    item.setSubscribed(false);
                                    containerPanel.revalidate();
                                    containerPanel.repaint();
                                }
                            }
                        });
                    } else if (closable) {
                        removeItem(item);
                    }
                });
        });
    }

    /**
     * {@link com.mqttpraser.ui.form.panel.MessageViewPanel#doClearMessages(Subscription, Runnable)}
     */
    private void removeItem(SubscriptionItem item) {
        if (mqttInstance.getProperties().isClearUnsubMessage()) {
            mqttInstance.applyEvent(eventListener -> {
                eventListener.clearMessages(item.getSubscription(), () -> {
                    subscriptions.remove(item);
                    containerPanel.remove(item);
                    containerPanel.revalidate();
                    containerPanel.repaint();
                });
            });
        } else {
            subscriptions.remove(item);
            containerPanel.remove(item);
            containerPanel.revalidate();
            containerPanel.repaint();
        }
    }

}
