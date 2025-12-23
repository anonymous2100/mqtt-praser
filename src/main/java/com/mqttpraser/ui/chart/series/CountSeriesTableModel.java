package com.mqttpraser.ui.chart.series;

import com.mqttpraser.util.LangUtil;

/**
 * @author ptma
 */
public class CountSeriesTableModel extends AbstractSeriesTableModel<CountSeriesProperties> {

    @Override
    public int getColumnCount() {
        return 5;
    }

    @Override
    public Object getValueAt(int row, int column) {
        switch (column) {
            case 0:
                return getSeries().get(row).getSeriesName();
            case 1:
                return getSeries().get(row).isDynamic();
            case 2:
                return getSeries().get(row).getMatch().getText();
            case 3:
                return getSeries().get(row).getMatchMode().getText();
            case 4:
                return getSeries().get(row).getMatchExpression().toString();
            default:
                return "";
        }
    }

    @Override
    public String getColumnName(int column) {
        switch (column) {
            case 0:
                return LangUtil.getString("SeriesName");
            case 1:
                return LangUtil.getString("Dynamic");
            case 2:
                return LangUtil.getString("Match");
            case 3:
                return LangUtil.getString("MatchMode");
            case 4:
                return LangUtil.getString("MatchExpression");
            default:
                return "-";
        }
    }

    @Override
    public Class<?> getColumnClass(int column) {
        if (column == 1) {
            return Boolean.class;
        }
        return Object.class;
    }

}
