package com.mqttpraser.ui.component.model;

import com.mqttpraser.mqtt.FavoriteSubscription;
import com.mqttpraser.util.LangUtil;
import lombok.Getter;

import javax.swing.table.AbstractTableModel;
import java.util.List;

/**
 * @author ptma
 */
@Getter
public class SubscriptionTableModel extends AbstractTableModel {

    private final List<FavoriteSubscription> subscriptions;

    public SubscriptionTableModel(List<FavoriteSubscription> subscriptions) {
        this.subscriptions = subscriptions;
    }

    public int appendRow() {
        subscriptions.add(new FavoriteSubscription("", 0));
        int row = subscriptions.size() - 1;
        fireTableRowsInserted(row, row);
        return row;
    }

    @Override
    public int getColumnCount() {
        return 3;
    }

    @Override
    public int getRowCount() {
        return subscriptions.size();
    }

    @Override
    public Object getValueAt(int row, int column) {
        switch (column) {
            case 0:
                return subscriptions.get(row).getTopic();
            case 1:
                return subscriptions.get(row).getQos();
            case 2:
                return subscriptions.get(row).getPayloadFormat();
            default:
                return "";
        }
    }

    @Override
    public String getColumnName(int column) {
        switch (column) {
            case 0:
                return LangUtil.getString("Topic");
            case 1:
                return LangUtil.getString("QoS");
            case 2:
                return LangUtil.getString("PayloadFormat");
            default:
                return "-";
        }
    }

    @Override
    public Class<?> getColumnClass(int column) {
        return String.class;
    }

    public FavoriteSubscription getRow(int row) {
        return subscriptions.get(row);
    }

    public void addRow(FavoriteSubscription subscription) {
        subscriptions.add(subscription);
        int insertedRow = subscriptions.size() - 1;
        fireTableRowsInserted(insertedRow, insertedRow);
    }

    public void removeRow(int row) {
        subscriptions.remove(row);
        fireTableRowsDeleted(row, row);
    }

    @Override
    public void setValueAt(Object aValue, int rowIndex, int columnIndex) {
        if (columnIndex == 0) {
            subscriptions.get(rowIndex).setTopic((String) aValue);
        } else if (columnIndex == 1) {
            subscriptions.get(rowIndex).setQos((Integer) aValue);
        } else if (columnIndex == 2) {
            subscriptions.get(rowIndex).setPayloadFormat((String) aValue);
        }
    }

    @Override
    public boolean isCellEditable(int rowIndex, int columnIndex) {
        return true;
    }
}
