package org.irkut.idea.science;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.ide.CopyPasteManager;
import com.intellij.openapi.project.Project;
import com.intellij.util.ui.JBUI;
import org.irkut.idea.sdk.IrkutProjectSettings;
import org.irkut.idea.sdk.IrkutSdkLibraryService;
import org.irkut.idea.ui.IrkutBundle;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.datatransfer.StringSelection;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Future;

final class IrkutScientificSymbolicPanel extends JPanel {
    private static final String OWNER="иркут.математика.Выражение";
    private static final String RESULT="Lиркут/математика/Выражение;";
    private enum Operation {
        DERIVATIVE("производная","(I)"+RESULT),
        SIMPLIFY("упростить","()"+RESULT),
        INTEGRAL("первообразная","()"+RESULT);
        final String method,descriptor;
        Operation(String method,String descriptor){this.method=method;this.descriptor=descriptor;}
        IrkutScientificTypedSdk.Function resolve(List<IrkutScientificTypedSdk.Function> methods){
            return methods.stream().filter(f->f.owner().equals(OWNER)&&f.name().equals(method)
                    &&f.descriptor().equals(descriptor)&&f.instance()).findFirst().orElse(null);
        }
    }

    private final Project project;
    private final JTextField formula=new JTextField("x^3+sin(x)",28);
    private final JTextField from=new JTextField("-3",6),to=new JTextField("3",6);
    private final JSpinner order=new JSpinner(new SpinnerNumberModel(1,1,16,1));
    private final JSpinner count=new JSpinner(new SpinnerNumberModel(1001,2,4096,1));
    private final JComboBox<Operation> operations=new JComboBox<>(Operation.values());
    private final JTextArea expression=new JTextArea(3,60);
    private final IrkutScientificPlot plot=new IrkutScientificPlot();
    private final JLabel status=new JLabel(" ");
    private final JButton run=new JButton(msg("science.sdk.run")),cancel=new JButton(msg("science.operation.cancel")),
            copy=new JButton(msg("science.function.code.copy")),export=new JButton(msg("science.export.title"));
    private Future<?> task;
    private int generation;
    private boolean closed,busy;

    private IrkutScientificSymbolicPanel(Project project){
        super(new BorderLayout(4,4));this.project=project;
        operations.setRenderer(new DefaultListCellRenderer(){
            @Override public Component getListCellRendererComponent(JList<?> list,Object value,int index,boolean selected,boolean focus){
                super.getListCellRendererComponent(list,value,index,selected,focus);
                if(value instanceof Operation op)setText(label(op));
                return this;
            }
        });
        var top=new JPanel(new BorderLayout(4,4));
        var input=new JPanel(new BorderLayout(4,4));
        input.add(new JLabel("f(x) ="),BorderLayout.WEST);input.add(formula,BorderLayout.CENTER);
        top.add(input,BorderLayout.NORTH);
        var controls=new JPanel(new FlowLayout(FlowLayout.LEADING,4,2));
        for(var item:List.of(operations,new JLabel(msg("science.symbolic.order")),order,new JLabel("X min:"),from,
                new JLabel("X max:"),to,new JLabel(msg("science.function.samples")),count,run,cancel))controls.add(item);
        top.add(controls,BorderLayout.CENTER);
        var hint=new JTextArea(msg("science.symbolic.hint"));hint.setFont(new JLabel().getFont());
        hint.setEditable(false);hint.setLineWrap(true);hint.setWrapStyleWord(true);hint.setRows(2);
        top.add(hint,BorderLayout.SOUTH);add(top,BorderLayout.NORTH);
        expression.setEditable(false);expression.setLineWrap(true);
        var result=new JPanel(new BorderLayout(4,4));
        result.add(new JLabel(msg("science.operation.result")),BorderLayout.NORTH);
        result.add(new JScrollPane(expression),BorderLayout.CENTER);
        var actions=new JPanel(new FlowLayout(FlowLayout.LEADING,4,2));
        actions.add(copy);actions.add(export);
        result.add(actions,BorderLayout.SOUTH);
        plot.setPreferredSize(JBUI.size(800,390));
        var graph=new JPanel(new BorderLayout(4,4));graph.add(plot,BorderLayout.CENTER);
        var legend=new JPanel(new FlowLayout(FlowLayout.LEADING));
        for(int i=0;i<2;i++){
            var item=new JLabel(msg(i==0?"science.symbolic.original":"science.symbolic.transformed"));
            item.setForeground(IrkutScientificPlot.seriesColor(i));legend.add(item);
        }
        graph.add(legend,BorderLayout.SOUTH);
        var split=new JSplitPane(JSplitPane.VERTICAL_SPLIT,result,graph);split.setResizeWeight(.2);
        add(split,BorderLayout.CENTER);add(status,BorderLayout.SOUTH);
        run.addActionListener(e->calculate());cancel.addActionListener(e->cancel());
        copy.addActionListener(e->CopyPasteManager.getInstance().setContents(new StringSelection(expression.getText())));
        export.addActionListener(e->IrkutScientificExport.choosePlot(this,plot));
        var listener=new DocumentListener(){
            @Override public void insertUpdate(DocumentEvent e){invalidateResult();}
            @Override public void removeUpdate(DocumentEvent e){invalidateResult();}
            @Override public void changedUpdate(DocumentEvent e){invalidateResult();}
        };
        for(var field:List.of(formula,from,to,((JSpinner.DefaultEditor)order.getEditor()).getTextField(),
                ((JSpinner.DefaultEditor)count.getEditor()).getTextField()))field.getDocument().addDocumentListener(listener);
        operations.addActionListener(e->{invalidateResult();updateControls();});
        order.addChangeListener(e->invalidate());count.addChangeListener(e->invalidate());
        clear();
        updateControls();
        status.setText(msg(resolve()==null?"science.symbolic.missing":"science.symbolic.ready"));
    }

    private IrkutScientificTypedSdk.Function resolve(){
        var op=(Operation)operations.getSelectedItem();
        return op==null?null:op.resolve(IrkutScientificTypedSdk.functions(IrkutSdkLibraryService.catalog(project)));
    }
    private void clear(){
        expression.setText("");copy.setEnabled(false);export.setEnabled(false);
        plot.update(List.of(),"X","Y",false);
    }
    private void invalidateResult(){
        if(closed||busy)return;
        generation++;clear();status.setText(msg("science.function.rebuild"));
    }
    private void updateControls(){
        formula.setEditable(!busy);from.setEditable(!busy);to.setEditable(!busy);
        operations.setEnabled(!busy);order.setEnabled(!busy&&operations.getSelectedItem()==Operation.DERIVATIVE);
        count.setEnabled(!busy);run.setEnabled(!busy);cancel.setEnabled(busy);
    }
    private void cancel(){
        generation++;if(task!=null)task.cancel(true);task=null;busy=false;clear();updateControls();
        status.setText(msg("science.operation.cancelled"));
    }
    private void calculate(){
        if(closed||busy||project.isDisposed())return;
        try{order.commitEdit();count.commitEdit();}
        catch(java.text.ParseException ex){status.setText(msg("science.function.invalid"));return;}
        var op=(Operation)operations.getSelectedItem();
        var catalog=IrkutSdkLibraryService.catalog(project);
        var fn=op==null?null:op.resolve(IrkutScientificTypedSdk.functions(catalog));
        if(fn==null){status.setText(msg("science.symbolic.missing"));return;}
        String input=formula.getText().strip();
        double min=IrkutScientificData.number(from.getText(),true),max=IrkutScientificData.number(to.getText(),true);
        int n=(Integer)count.getValue(),k=(Integer)order.getValue();
        if(input.isEmpty()||input.length()>4096||!Double.isFinite(min)||!Double.isFinite(max)||min>=max||
                n<2||n>4096||k<1||k>16){status.setText(msg("science.function.invalid"));return;}
        if(JOptionPane.showConfirmDialog(this,msg("science.sdk.trust")+"\n"+fn.artifact(),
                msg("science.sdk.title"),JOptionPane.OK_CANCEL_OPTION,JOptionPane.WARNING_MESSAGE)!=JOptionPane.OK_OPTION)return;
        String java=IrkutProjectSettings.getInstance(project).javaExecutable();
        int current=++generation;busy=true;clear();updateControls();status.setText(msg("workspace.working"));
        task=ApplicationManager.getApplication().executeOnPooledThread(()->{
            IrkutScientificSession.SymbolicResult answer=null;String error=null;
            try(var session=IrkutScientificTypedSdk.openSession(fn,catalog,java)){
                answer=op==Operation.DERIVATIVE?session.symbolic(fn,min,max,n,input,k):session.symbolic(fn,min,max,n,input);
            }catch(InterruptedException ex){Thread.currentThread().interrupt();return;}
            catch(java.io.IOException|RuntimeException ex){error=ex.getMessage()==null?ex.toString():ex.getMessage();}
            var value=answer;String failure=error;
            SwingUtilities.invokeLater(()->{
                if(closed||project.isDisposed()||current!=generation)return;
                task=null;busy=false;updateControls();
                if(catalog!=IrkutSdkLibraryService.catalog(project)){
                    status.setText(msg("science.operation.sdk.changed"));return;
                }
                if(failure!=null){expression.setText(failure);status.setText(msg("workspace.error"));return;}
                expression.setText(value.expression());expression.setCaretPosition(0);
                var series=List.of(series(0,value.samples()[0],value.samples()[1]),
                        series(1,value.samples()[0],value.samples()[2]));
                plot.update(series,"X","Y",false,List.of(msg("science.symbolic.original"),msg("science.symbolic.transformed")));
                copy.setEnabled(true);
                export.setEnabled(series.stream().anyMatch(s->s.statistics().count()>0));
                status.setText(msg(op==Operation.INTEGRAL?"science.symbolic.constant":"science.symbolic.sampled"));
            });
        });
    }

    private static IrkutScientificData.Series series(int id,double[] x,double[] y){
        var points=new ArrayList<IrkutScientificData.Point>(x.length);int valid=0;
        for(int i=0;i<x.length;i++){
            points.add(new IrkutScientificData.Point(x[i],y[i]));
            if(Double.isFinite(y[i]))valid++;
        }
        return new IrkutScientificData.Series(id,points,new IrkutScientificData.Statistics(valid,x.length-valid,
                Double.NaN,Double.NaN,Double.NaN,Double.NaN));
    }
    private static String label(Operation op){return msg("science.symbolic."+op.name().toLowerCase(Locale.ROOT));}
    static void open(Project project,Component parent){
        var panel=new IrkutScientificSymbolicPanel(project);
        try{JOptionPane.showMessageDialog(parent,panel,msg("science.symbolic.title"),JOptionPane.PLAIN_MESSAGE);}
        finally{panel.closed=true;panel.generation++;if(panel.task!=null)panel.task.cancel(true);}
    }
    private static String msg(String key){return IrkutBundle.message(key);}
}
