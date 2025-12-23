package com.mqttpraser.ui.form.panel;

import com.mqttpraser.mqtt.*;
import com.mqttpraser.ui.chart.BaseChartFrame;
import com.mqttpraser.ui.chart.series.SeriesProperties;
import com.mqttpraser.ui.component.MessageTable;
import com.mqttpraser.ui.event.InstanceEventListener;

import java.util.List;
import java.util.function.Consumer;

/**
 * @author ptma
 */
public interface MqttInstance {

    MqttProperties getProperties();

    void initMqttClient();

    void connect();

    void disconnect(boolean withFail);

    boolean isConnected();

    ConnectionStatus getConnectionStatus();

    boolean subscribe(final Subscription subscription);

    void unsubscribe(final Subscription subscription, Consumer<Boolean> unsubscribed);

    void setPayloadFormat(String format);

    String getPayloadFormat();

    MessageTable getMessageTable();

    default List<MqttMessage> getMessage() {
        return getMessageTable().getMessage();
    }

    void addEventListener(InstanceEventListener eventListener);

    void removeEventListener(InstanceEventListener eventListener);

    void applyEvent(Consumer<InstanceEventListener> action);

    void messageReceived(MqttMessage message);

    void publishMessage(PublishedMqttMessage message);

    void registerChartFrame(BaseChartFrame<? extends SeriesProperties> chartFrame);

    void unregisterChartFrame(BaseChartFrame<? extends SeriesProperties> chartFrame);

    boolean close();
}
