package org.irkut.idea.science;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.ide.CopyPasteManager;
import com.intellij.openapi.project.Project;
import com.intellij.util.ui.JBUI;
import org.irkut.idea.sdk.IrkutProjectSettings;
import org.irkut.idea.sdk.IrkutSdkCatalog;
import org.irkut.idea.sdk.IrkutSdkLibraryService;
import org.irkut.idea.ui.IrkutBundle;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.datatransfer.StringSelection;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Future;

final class IrkutScientificUnitsPanel extends JPanel {
    private final Project project;
    private final IrkutSdkCatalog.Catalog catalog;
    private final JComboBox<IrkutScientificUnitsModel.Operation> operation=new JComboBox<>(IrkutScientificUnitsModel.Operation.values());
    private final JComboBox<String> first=new JComboBox<>(),second=new JComboBox<>(),target=new JComboBox<>();
    private final JTextField x=new JTextField("36"),y=new JTextField("10");
    private final JSpinner exponent=new JSpinner(new SpinnerNumberModel(2,-16,16,1));
    private final JTextArea output=new JTextArea(8,50);
    private final JLabel status=new JLabel(" ");
    private final JButton run=new JButton(msg("science.sdk.run")),cancel=new JButton(msg("science.operation.cancel")),
            copy=new JButton(msg("science.function.code.copy"));
    private Future<?> task;
    private boolean closed,busy;
    private int generation;

    private IrkutScientificUnitsPanel(Project project){
        super(new BorderLayout(6,6));this.project=project;catalog=IrkutSdkLibraryService.catalog(project);
        var names=IrkutScientificUnitsModel.names(catalog);
        target.addItem("");
        for(String name:names){first.addItem(name);second.addItem(name);target.addItem(name);}
        if(names.contains("КИЛОМЕТР_В_ЧАС"))first.setSelectedItem("КИЛОМЕТР_В_ЧАС");
        if(names.contains("МЕТР_В_СЕКУНДУ"))target.setSelectedItem("МЕТР_В_СЕКУНДУ");
        if(names.contains("МЕТР"))second.setSelectedItem("МЕТР");
        target.setRenderer(new DefaultListCellRenderer(){
            @Override public Component getListCellRendererComponent(JList<?> list,Object value,int index,boolean selected,boolean focus){
                super.getListCellRendererComponent(list,value,index,selected,focus);
                if("".equals(value))setText(msg("science.units.si.only"));
                return this;
            }
        });
        operation.setRenderer(new DefaultListCellRenderer(){
            @Override public Component getListCellRendererComponent(JList<?> list,Object value,int index,boolean selected,boolean focus){
                super.getListCellRendererComponent(list,value,index,selected,focus);
                if(value instanceof IrkutScientificUnitsModel.Operation op)setText(msg("science.units.op."+op.name().toLowerCase(Locale.ROOT)));
                return this;
            }
        });
        var fields=new JPanel(new GridLayout(0,2,6,6));
        fields.add(new JLabel(msg("science.matrix.select")));fields.add(operation);
        fields.add(new JLabel(msg("science.units.value.a")));fields.add(x);
        fields.add(new JLabel(msg("science.units.unit.a")));fields.add(first);
        fields.add(new JLabel(msg("science.units.value.b")));fields.add(y);
        fields.add(new JLabel(msg("science.units.unit.b")));fields.add(second);
        fields.add(new JLabel(msg("science.units.exponent")));fields.add(exponent);
        fields.add(new JLabel(msg("science.units.target")));fields.add(target);
        var hint=new JTextArea(msg("science.units.hint"));hint.setEditable(false);
        hint.setFont(new JLabel().getFont());hint.setLineWrap(true);hint.setWrapStyleWord(true);hint.setRows(3);
        var top=new JPanel(new BorderLayout(4,4));top.add(fields,BorderLayout.CENTER);top.add(hint,BorderLayout.SOUTH);
        add(top,BorderLayout.NORTH);
        output.setEditable(false);output.setLineWrap(true);output.setWrapStyleWord(true);
        add(new JScrollPane(output),BorderLayout.CENTER);
        var buttons=new JPanel(new FlowLayout(FlowLayout.LEADING));buttons.add(run);buttons.add(cancel);buttons.add(copy);
        var bottom=new JPanel(new BorderLayout());bottom.add(buttons,BorderLayout.NORTH);bottom.add(status,BorderLayout.SOUTH);
        add(bottom,BorderLayout.SOUTH);setPreferredSize(JBUI.size(620,520));
        for(var box:List.of(first,second,target))box.addActionListener(e->{stale();updateControls();});
        operation.addActionListener(e->{
            if(selected()!=IrkutScientificUnitsModel.Operation.CONVERT)target.setSelectedItem("");
            stale();updateControls();
        });
        var listener=new DocumentListener(){
            @Override public void insertUpdate(DocumentEvent e){stale();}
            @Override public void removeUpdate(DocumentEvent e){stale();}
            @Override public void changedUpdate(DocumentEvent e){stale();}
        };
        for(var field:List.of(x,y,((JSpinner.DefaultEditor)exponent.getEditor()).getTextField()))
            field.getDocument().addDocumentListener(listener);
        exponent.addChangeListener(e->stale());
        run.addActionListener(e->calculate());cancel.addActionListener(e->cancel());
        copy.addActionListener(e->CopyPasteManager.getInstance().setContents(new StringSelection(output.getText())));
        copy.setEnabled(false);updateControls();
        status.setText(msg(names.isEmpty()?"science.units.missing":"science.units.ready"));
    }

    private IrkutScientificUnitsModel.Operation selected(){return (IrkutScientificUnitsModel.Operation)operation.getSelectedItem();}
    private void updateControls(){
        var op=selected();boolean enabled=!busy;
        operation.setEnabled(enabled);first.setEnabled(enabled);x.setEditable(enabled);
        second.setEnabled(enabled&&op.binary());y.setEditable(enabled&&op.binary());
        exponent.setEnabled(enabled&&op==IrkutScientificUnitsModel.Operation.POWER);
        target.setEnabled(enabled);run.setEnabled(enabled&&first.getItemCount()>0);cancel.setEnabled(busy);
    }
    private void stale(){
        if(busy||closed)return;
        generation++;output.setText("");copy.setEnabled(false);status.setText(" ");
    }
    private void cancel(){
        generation++;if(task!=null)task.cancel(true);task=null;busy=false;
        output.setText("");copy.setEnabled(false);updateControls();status.setText(msg("science.operation.cancelled"));
    }
    private void calculate(){
        if(busy||closed||project.isDisposed())return;
        if(catalog!=IrkutSdkLibraryService.catalog(project)){status.setText(msg("science.operation.sdk.changed"));return;}
        var op=selected();String a=(String)first.getSelectedItem(),b=(String)second.getSelectedItem(),t=(String)target.getSelectedItem();
        if(a==null||b==null||t==null)return;
        double v,w;int power;
        try{
            exponent.commitEdit();power=(Integer)exponent.getValue();
            v=Double.parseDouble(x.getText().strip().replace(',','.'));
            w=op.binary()?Double.parseDouble(y.getText().strip().replace(',','.')):0;
            if(!Double.isFinite(v)||!Double.isFinite(w)||power< -16||power>16||
                    (op==IrkutScientificUnitsModel.Operation.CONVERT&&t.isEmpty()))throw new IllegalArgumentException();
        }catch(IllegalArgumentException|java.text.ParseException ex){status.setText(msg("science.units.invalid"));return;}
        var owner=catalog.types().get(IrkutScientificWire.UNITS_OWNER);
        if(owner==null){status.setText(msg("science.units.missing"));return;}
        if(JOptionPane.showConfirmDialog(this,msg("science.sdk.trust")+"\n"+owner.artifact(),
                msg("science.sdk.title"),JOptionPane.OK_CANCEL_OPTION,JOptionPane.WARNING_MESSAGE)!=JOptionPane.OK_OPTION)return;
        String java=IrkutProjectSettings.getInstance(project).javaExecutable();
        int current=++generation;busy=true;output.setText("");copy.setEnabled(false);updateControls();
        status.setText(msg("workspace.working"));
        task=ApplicationManager.getApplication().executeOnPooledThread(()->{
            IrkutScientificSession.UnitsResult result=null;String error=null;
            try(var session=IrkutScientificSession.openUnits(catalog,java)){
                result=session.units(op.name(),a,v,b,w,t,power);
            }catch(InterruptedException ex){Thread.currentThread().interrupt();return;}
            catch(java.io.IOException|RuntimeException ex){error=ex.getMessage()==null?ex.toString():ex.getMessage();}
            var value=result;String failure=error;
            SwingUtilities.invokeLater(()->{
                if(closed||project.isDisposed()||current!=generation)return;
                task=null;busy=false;updateControls();
                if(catalog!=IrkutSdkLibraryService.catalog(project)){status.setText(msg("science.operation.sdk.changed"));return;}
                if(failure!=null){output.setText(failure);status.setText(msg("workspace.error"));return;}
                String dim=IrkutScientificUnitsModel.dimension(value.dimension());
                String text=(value.hasTarget()?msg("science.operation.result")+": "+value.converted()+" "+value.symbol()+"\n\n":"")
                        +msg("science.units.si")+": "+value.si()+" "+dim+"\n"
                        +msg("science.units.dimension")+": "+dim+"\n"+msg("science.units.exponents")+": "+value.dimension()+"\n"
                        +msg("science.units.absolute")+": "+msg(value.absolute()?"science.units.yes":"science.units.no");
                output.setText(text);output.setCaretPosition(0);copy.setEnabled(true);
                status.setText(msg("science.operation.result"));
            });
        });
    }
    static void open(Project project,Component parent){
        var panel=new IrkutScientificUnitsPanel(project);
        try{JOptionPane.showMessageDialog(parent,panel,msg("science.units.title"),JOptionPane.PLAIN_MESSAGE);}
        finally{panel.closed=true;panel.generation++;if(panel.task!=null)panel.task.cancel(true);}
    }
    private static String msg(String key){return IrkutBundle.message(key);}
}
