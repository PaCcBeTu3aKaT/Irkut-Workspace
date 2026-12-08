package org.irkut.idea.science;

import com.intellij.ui.components.JBScrollPane;
import org.irkut.idea.ui.IrkutBundle;
import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;

final class IrkutScientificGridDialog extends JPanel {
    private final IrkutScientificGrid grid;
    private final String typeName;
    private final Class<?> type;
    private final JTable table;
    private final AbstractTableModel model;
    private final JSpinner rows, columns;
    private final JLabel status = new JLabel(" ");

    private IrkutScientificGridDialog(String name, Class<?> type, IrkutScientificGrid grid) {
        super(new BorderLayout(4,4));
        this.grid = grid; this.typeName = name; this.type = type;
        boolean vector = type != double[][].class;
        boolean complex = name.equals("иркут.математика.Комплексное");
        model = new AbstractTableModel() {
            @Override public int getRowCount() { return grid.rows(); }
            @Override public int getColumnCount() { return grid.columns(); }
            @Override public String getColumnName(int c) {
                if (complex) return c == 0 ? "Re" : "Im";
                return Integer.toString(c+1);
            }
            @Override public Object getValueAt(int r, int c) { return grid.get(r,c); }
            @Override public boolean isCellEditable(int r, int c) { return true; }
            @Override public void setValueAt(Object v,int r,int c) { grid.set(r,c,String.valueOf(v)); fireTableCellUpdated(r,c); }
        };
        table = new JTable(model);
        table.setCellSelectionEnabled(true);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.setPreferredScrollableViewportSize(new java.awt.Dimension(560,260));
        rows = new JSpinner(new SpinnerNumberModel(grid.rows(),1,IrkutScientificWire.MAX_ROWS,1));
        columns = new JSpinner(new SpinnerNumberModel(grid.columns(),1,IrkutScientificGrid.MAX_COLUMNS,1));
        rows.setEnabled(!vector); columns.setEnabled(!complex);
        var controls = new JPanel(new FlowLayout(FlowLayout.LEADING));
        controls.add(new JLabel(msg("science.grid.rows"))); controls.add(rows);
        controls.add(new JLabel(msg("science.grid.columns"))); controls.add(columns);
        var resize = new JButton(msg("science.grid.resize"));
        resize.addActionListener(e -> changeSize()); controls.add(resize);
        var paste = new JButton(msg("science.grid.paste"));
        paste.addActionListener(e -> paste()); controls.add(paste);
        add(controls,BorderLayout.NORTH);
        add(new JBScrollPane(table),BorderLayout.CENTER);
        add(status,BorderLayout.SOUTH);
    }

    private boolean commit() { return !table.isEditing() || table.getCellEditor().stopCellEditing(); }

    private void changeSize() {
        if (!commit()) return;
        try {
            rows.commitEdit(); columns.commitEdit();
            int r=(Integer)rows.getValue(), c=(Integer)columns.getValue();
            if ((r < grid.rows() || c < grid.columns()) && JOptionPane.showConfirmDialog(this,
                    msg("science.grid.shrink"),msg("science.grid.title"),JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
            grid.resize(r,c); model.fireTableStructureChanged(); status.setText(" ");
        } catch (IllegalArgumentException | java.text.ParseException ex) { status.setText(ex.getMessage()); }
    }

    private void paste() {
        if (!commit()) return;
        try {
            String text=(String)Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
            int r=Math.max(0,table.getSelectedRow()), c=Math.max(0,table.getSelectedColumn());
            if (type != double[][].class) text=text.strip().replaceAll("\\R"," ");
            grid.paste(text,r,c);
            rows.setValue(grid.rows()); columns.setValue(grid.columns());
            model.fireTableStructureChanged(); status.setText(" ");
        } catch (Exception ex) { status.setText(ex.getMessage()==null ? msg("workspace.error") : ex.getMessage()); }
    }

    static String edit(Component parent, String name, Class<?> type, String initial) {
        try {
            boolean complex=name.equals("иркут.математика.Комплексное");
            Object value = initial.isBlank() ? (type==double[][].class ? new double[][]{{0,0},{0,0}}
                    : type==int[].class ? new int[]{0,0} : new double[]{0,0})
                    : IrkutScientificValues.parse(name,type,initial);
            var panel=new IrkutScientificGridDialog(name,type,IrkutScientificGrid.from(value,complex));
            while (JOptionPane.showConfirmDialog(parent,panel,msg("science.grid.title"),JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE)==JOptionPane.OK_OPTION) {
                try {
                    if (!panel.commit()) continue;
                    String next=panel.grid.text();
                    IrkutScientificValues.parse(name,type,next);
                    return next;
                } catch (IllegalArgumentException ex) { panel.status.setText(ex.getMessage()); }
            }
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(parent,ex.getMessage(),msg("workspace.error"),JOptionPane.ERROR_MESSAGE);
        }
        return null;
    }

    private static String msg(String key) { return IrkutBundle.message(key); }
}
