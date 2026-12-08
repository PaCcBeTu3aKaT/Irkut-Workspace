package org.irkut.idea.science;

import org.irkut.idea.ui.IrkutBundle;
import com.intellij.util.ui.JBUI;
import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.Component;
import java.util.Arrays;

final class IrkutScientificTensorDialog extends JPanel {
    private final JTextField shape = new JTextField();
    private final JTextArea data = new JTextArea(8,44);
    private final JLabel status = new JLabel(" ");
    private final JPanel preview = new JPanel(new BorderLayout());

    private IrkutScientificTensorDialog(String initial) {
        super(new BorderLayout(4,4));
        String[] parts = initial.strip().split("\\R",2);
        shape.setText(initial.isBlank()?"2 2 2":parts[0]);
        data.setText(initial.isBlank()?"1 2 3 4 5 6 7 8":parts.length==2?parts[1]:"");
        var top=new JPanel(new BorderLayout(4,4));
        top.add(new JLabel(msg("science.tensor.shape")),BorderLayout.WEST);
        top.add(shape,BorderLayout.CENTER);
        var check=new JButton(msg("science.tensor.preview"));
        check.addActionListener(e->refresh());
        top.add(check,BorderLayout.EAST);
        add(top,BorderLayout.NORTH);
        data.setLineWrap(true);
        var inputs=new JPanel(new BorderLayout(4,4));
        inputs.add(new JLabel(msg("science.tensor.data")),BorderLayout.NORTH);
        inputs.add(new JScrollPane(data),BorderLayout.CENTER);
        var split=new JSplitPane(JSplitPane.VERTICAL_SPLIT,inputs,preview);
        split.setResizeWeight(.3);
        split.setPreferredSize(JBUI.size(640,440));
        add(split,BorderLayout.CENTER);
        add(status,BorderLayout.SOUTH);
        var listener = new javax.swing.event.DocumentListener() {
            @Override public void insertUpdate(javax.swing.event.DocumentEvent e){stale();}
            @Override public void removeUpdate(javax.swing.event.DocumentEvent e){stale();}
            @Override public void changedUpdate(javax.swing.event.DocumentEvent e){stale();}
        };
        shape.getDocument().addDocumentListener(listener);
        data.getDocument().addDocumentListener(listener);
        refresh();
    }
    private void stale(){
        preview.removeAll();preview.revalidate();preview.repaint();
        status.setText(msg("science.tensor.preview"));
    }
    private String value(){return shape.getText().strip()+"\n"+data.getText().strip().replaceAll("\\R"," ");}
    private IrkutScientificTensor parsed(){
        return new IrkutScientificTensor((double[][])IrkutScientificValues.parse("иркут.математика.Тензор",double[][].class,value()));
    }
    private void refresh(){
        preview.removeAll();
        try{
            var tensor=parsed();
            preview.add(new IrkutScientificTensorView(tensor),BorderLayout.CENTER);
            status.setText(Arrays.toString(tensor.shape())+" · "+tensor.count());
        }catch(IllegalArgumentException ex){status.setText(ex.getMessage());}
        preview.revalidate();preview.repaint();
    }
    static String edit(Component parent,String initial){
        var panel=new IrkutScientificTensorDialog(initial);
        while(JOptionPane.showConfirmDialog(parent,panel,msg("science.tensor.edit"),
                JOptionPane.OK_CANCEL_OPTION,JOptionPane.PLAIN_MESSAGE)==JOptionPane.OK_OPTION){
            try{panel.parsed();return panel.value();}
            catch(IllegalArgumentException ex){panel.status.setText(ex.getMessage());}
        }
        return null;
    }
    private static String msg(String key){return IrkutBundle.message(key);}
}
