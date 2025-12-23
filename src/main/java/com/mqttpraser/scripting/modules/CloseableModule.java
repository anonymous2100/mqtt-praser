package com.mqttpraser.scripting.modules;

public interface CloseableModule {

    void onClose(Runnable callback);

    void close();
}
