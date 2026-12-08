package org.irkut.idea.science;

import com.intellij.openapi.project.Project;
import com.intellij.util.ui.JBUI;
import org.irkut.idea.sdk.IrkutSdkLibraryService;
import org.irkut.idea.ui.IrkutBundle;
import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.Component;
import java.util.Locale;

final class IrkutScientificMatrixPanel extends JPanel {
    private final JComboBox<IrkutScientificMatrixOperations.Operation> operations =
            new JComboBox<>(IrkutScientificMatrixOperations.Operation.values());
    private final JLabel availability = new JLabel();
    private final JTextArea details = new JTextArea(5, 50);
    private final JButton open = new JButton(msg("science.catalog.open"));
    private final Project project;

    private IrkutScientificMatrixPanel(Project project) {
        super(new BorderLayout(6,6));
        this.project = project;
        operations.setRenderer(new DefaultListCellRenderer(){
            @Override public Component getListCellRendererComponent(JList<?> list,Object value,int index,boolean selected,boolean focus){
                super.getListCellRendererComponent(list,value,index,selected,focus);
                if(value instanceof IrkutScientificMatrixOperations.Operation op) setText(label(op));
                return this;
            }
        });
        var top=new JPanel(new BorderLayout(4,4));
        top.add(new JLabel(msg("science.matrix.select")),BorderLayout.NORTH);
        top.add(operations,BorderLayout.CENTER);
        top.add(availability,BorderLayout.SOUTH);
        add(top,BorderLayout.NORTH);
        details.setEditable(false);details.setLineWrap(true);details.setWrapStyleWord(true);
        details.setFont(new JLabel().getFont());
        add(new JScrollPane(details),BorderLayout.CENTER);
        add(open,BorderLayout.SOUTH);
        setPreferredSize(JBUI.size(580,250));
        operations.addActionListener(e->refresh());
        open.addActionListener(e->{
            var op=(IrkutScientificMatrixOperations.Operation)operations.getSelectedItem();
            var catalog=IrkutSdkLibraryService.catalog(project);
            var method=op==null?null:op.resolve(IrkutScientificTypedSdk.functions(catalog));
            if(method==null){refresh();return;}
            IrkutScientificOperationPanel.open(project,this,method,catalog,op.labels,op.initial);
        });
        refresh();
    }
    private void refresh(){
        var op=(IrkutScientificMatrixOperations.Operation)operations.getSelectedItem();
        if(op==null){open.setEnabled(false);return;}
        var function=op.resolve(IrkutScientificTypedSdk.functions(IrkutSdkLibraryService.catalog(project)));
        availability.setText(msg(function==null?"science.matrix.missing":"science.matrix.available"));
        open.setEnabled(function!=null);
        details.setText(label(op)+"\n\n"+op.owner+"."+op.method+op.descriptor+"\n\n"+
                msg(op.owner.endsWith(".ЛинейнаяАлгебра")?"science.matrix.commons":"science.matrix.core"));
        details.setCaretPosition(0);
    }
    private static String label(IrkutScientificMatrixOperations.Operation op){
        return msg("science.matrix.op."+op.name().toLowerCase(Locale.ROOT));
    }
    static void open(Project project,Component parent){
        JOptionPane.showMessageDialog(parent,new IrkutScientificMatrixPanel(project),msg("science.matrix.title"),JOptionPane.PLAIN_MESSAGE);
    }
    private static String msg(String key){return IrkutBundle.message(key);}
}
