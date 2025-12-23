package com.mqttpraser.ui.chart.series;

import com.mqttpraser.util.LangUtil;

/**
 * @author ptma
 */
public class ValueSeriesTableModel extends AbstractSeriesTableModel<ValueSeriesProperties> {

    @Override
    public int getColumnCount() {
        return 6;
    }

    @Override
    public Object getValueAt(int row, int column) {
        ValueSeriesProperties item = getSeries().get(row);
        switch (column) {
            case 0:
                return item.getSeriesName();
            case 1:
                return item.getMatch().getText();
            case 2:
                return item.getMatchMode().getText();
            case 3:
                return item.getMatchExpression().toString();
            case 4:
                return item.getExtractingMode().getText();
            case 5:
                return item.getExtractingExpression();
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
                return LangUtil.getString("Match");
            case 2:
                return LangUtil.getString("MatchMode");
            case 3:
                return LangUtil.getString("MatchExpression");
            case 4:
                return LangUtil.getString("ExtractingMode");
            case 5:
                return LangUtil.getString("ExtractingExpression");
            default:
                return "-";
        }
    }
}
