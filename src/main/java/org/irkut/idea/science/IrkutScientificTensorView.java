package org.irkut.idea.science;

import org.irkut.idea.ui.IrkutBundle;
import com.intellij.util.ui.JBUI;
import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.Arrays;

final class IrkutScientificTensorView extends JPanel {
    private final IrkutScientificTensor tensor;
    private final JComboBox<Integer> rows = new JComboBox<>(), columns = new JComboBox<>();
    private final JSpinner[] fixed;
    private final JPanel coordinates = new JPanel(new GridLayout(0, 2, 4, 4));
    private final JPanel content = new JPanel(new BorderLayout());
    private final JLabel status = new JLabel(" ");
    private boolean adjusting;

    IrkutScientificTensorView(IrkutScientificTensor tensor) {
        super(new BorderLayout(4,4));
        this.tensor = tensor;
        fixed = new JSpinner[tensor.rank()];
        for (int i=0;i<tensor.rank();i++) {
            rows.addItem(i+1);
            if(tensor.rank()>1) columns.addItem(i+1);
            fixed[i]=new JSpinner(new SpinnerNumberModel(1,1,tensor.size(i),1));
            coordinates.add(new JLabel(msg("science.tensor.axis")+" "+(i+1)+" ("+tensor.size(i)+")"));
            coordinates.add(fixed[i]);
            fixed[i].addChangeListener(e->refresh());
        }
        if(tensor.rank()==1) {
            columns.addItem(0);
            columns.setEnabled(false);
        } else columns.setSelectedIndex(1);
        rows.setSelectedIndex(0);
        var controls = new JPanel(new GridLayout(0,2,4,4));
        controls.add(new JLabel(msg("science.tensor.row.axis"))); controls.add(rows);
        controls.add(new JLabel(msg("science.tensor.column.axis"))); controls.add(columns);
        var top = new JPanel(new BorderLayout(4,4));
        top.add(new JLabel(msg("science.tensor.shape")+": "+Arrays.toString(tensor.shape())),BorderLayout.NORTH);
        top.add(controls,BorderLayout.CENTER);
        var scroll=new JScrollPane(coordinates);
        scroll.setPreferredSize(JBUI.size(280,Math.min(120,32*tensor.rank())));
        top.add(scroll,BorderLayout.SOUTH);
        add(top,BorderLayout.NORTH);
        add(content,BorderLayout.CENTER);
        add(status,BorderLayout.SOUTH);
        rows.addActionListener(e->changeAxes(true));
        columns.addActionListener(e->changeAxes(false));
        refresh();
    }

    private void changeAxes(boolean rowChanged) {
        if(adjusting)return;
        adjusting=true;
        try {
            if(rows.getSelectedIndex()==columns.getSelectedIndex() && tensor.rank()>1) {
                var other=rowChanged?columns:rows;
                other.setSelectedIndex((other.getSelectedIndex()+1)%tensor.rank());
            }
        } finally {adjusting=false;}
        refresh();
    }

    private void refresh() {
        if(adjusting)return;
        int r=rows.getSelectedIndex(), c=tensor.rank()==1?-1:columns.getSelectedIndex();
        int[] at=new int[fixed.length];
        for(int i=0;i<fixed.length;i++){
            fixed[i].setEnabled(i!=r&&i!=c);
            at[i]=(Integer)fixed[i].getValue()-1;
        }
        content.removeAll();
        try {
            double[][] slice=tensor.slice(r,c,at);
            var view=new IrkutScientificResultView("double[][]");
            view.showValue(slice,IrkutScientificValues.format(slice));
            content.add(view,BorderLayout.CENTER);
            status.setText(slice.length+" × "+slice[0].length+" · "+msg("science.tensor.local.scale"));
        } catch(IllegalArgumentException ex) {
            status.setText(ex.getMessage());
        }
        content.revalidate();content.repaint();
    }
    private static String msg(String key){return IrkutBundle.message(key);}
}
