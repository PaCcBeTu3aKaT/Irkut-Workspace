package org.irkut.idea.science;

import com.intellij.util.ui.JBUI;
import org.irkut.idea.ui.IrkutBundle;
import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.Component;

final class IrkutScientificSparsePanel extends JPanel {
    private final JTextArea input=new JTextArea("1000 1000\n1 1 4\n1 2 -1\n2 1 -1\n2 2 4\n500 500 2\n1000 1000 3",8,48);
    private final JPanel output=new JPanel(new BorderLayout());
    private final JLabel status=new JLabel(" ");

    private IrkutScientificSparsePanel(){
        super(new BorderLayout(4,4));
        var top=new JPanel(new BorderLayout(4,4));
        var hint=new JTextArea(msg("science.sparse.hint"));
        hint.setEditable(false);hint.setLineWrap(true);hint.setWrapStyleWord(true);hint.setRows(3);
        hint.setFont(new JLabel().getFont());
        top.add(hint,BorderLayout.NORTH);
        top.add(new JScrollPane(input),BorderLayout.CENTER);
        var button=new JButton(msg("science.function.build"));
        button.addActionListener(e->build());
        top.add(button,BorderLayout.SOUTH);
        var split=new JSplitPane(JSplitPane.VERTICAL_SPLIT,top,output);
        split.setResizeWeight(.3);
        split.setPreferredSize(JBUI.size(800,580));
        add(split,BorderLayout.CENTER);add(status,BorderLayout.SOUTH);
        input.getDocument().addDocumentListener(new javax.swing.event.DocumentListener(){
            @Override public void insertUpdate(javax.swing.event.DocumentEvent e){stale();}
            @Override public void removeUpdate(javax.swing.event.DocumentEvent e){stale();}
            @Override public void changedUpdate(javax.swing.event.DocumentEvent e){stale();}
        });
        build();
    }
    private void stale(){
        output.removeAll();output.revalidate();output.repaint();
        status.setText(msg("science.function.rebuild"));
    }
    private void build(){
        output.removeAll();
        try{
            var matrix=IrkutScientificSparse.parse(input.getText());
            output.add(new IrkutScientificSparseView(matrix),BorderLayout.CENTER);
            status.setText(" ");
        }catch(IllegalArgumentException ex){status.setText(msg("science.sparse.invalid.input")+": "+ex.getMessage());}
        output.revalidate();output.repaint();
    }
    static void open(Component parent){
        JOptionPane.showMessageDialog(parent,new IrkutScientificSparsePanel(),msg("science.sparse.title"),JOptionPane.PLAIN_MESSAGE);
    }
    private static String msg(String key){return IrkutBundle.message(key);}
}
