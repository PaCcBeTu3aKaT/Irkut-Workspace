package org.irkut.idea.science;

import com.intellij.ui.JBColor;
import com.intellij.util.ui.JBUI;
import org.irkut.idea.ui.IrkutBundle;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Locale;

final class IrkutScientificSparseView extends JPanel {
    private final IrkutScientificSparse matrix;
    private final JSpinner r1,r2,c1,c2;
    private final JTextField threshold = new JTextField("0",8);
    private final JLabel stats = new JLabel(), error = new JLabel(" ");
    private final Pattern pattern = new Pattern();
    private final JPanel coordinates = new JPanel(new BorderLayout());
    private double epsilon;

    IrkutScientificSparseView(IrkutScientificSparse matrix) {
        super(new BorderLayout(4,4));
        this.matrix=matrix;
        r1=spinner(1,matrix.rows()); r2=spinner(matrix.rows(),matrix.rows());
        c1=spinner(1,matrix.columns()); c2=spinner(matrix.columns(),matrix.columns());
        var controls = new JPanel(new FlowLayout(FlowLayout.LEADING,4,2));
        controls.add(new JLabel(msg("science.grid.rows"))); controls.add(r1); controls.add(r2);
        controls.add(new JLabel(msg("science.grid.columns"))); controls.add(c1); controls.add(c2);
        controls.add(new JLabel("|a| >")); controls.add(threshold);
        var apply = new JButton(msg("science.sparse.apply")); controls.add(apply);
        var reset = new JButton(msg("science.sparse.reset")); controls.add(reset);
        apply.addActionListener(e->refresh());
        reset.addActionListener(e->{
            r1.setValue(1);r2.setValue(matrix.rows());c1.setValue(1);c2.setValue(matrix.columns());
            threshold.setText("0");refresh();
        });
        var top=new JPanel(new BorderLayout());
        top.add(controls,BorderLayout.NORTH);top.add(stats,BorderLayout.SOUTH);
        add(top,BorderLayout.NORTH);
        var tabs=new JTabbedPane();
        tabs.addTab(msg("science.sparse.pattern"),pattern);
        tabs.addTab(msg("science.sparse.coordinates"),coordinates);
        add(tabs,BorderLayout.CENTER);
        var bottom=new JPanel(new BorderLayout());
        bottom.add(new JLabel(msg("science.sparse.legend")),BorderLayout.NORTH);
        bottom.add(error,BorderLayout.SOUTH);
        add(bottom,BorderLayout.SOUTH);
        refresh();
    }
    private static JSpinner spinner(int value,int max) {
        return new JSpinner(new SpinnerNumberModel(value,1,max,1));
    }

    private void refresh() {
        try {
            for(var field:List.of(r1,r2,c1,c2))field.commitEdit();
            int a=(Integer)r1.getValue()-1,b=(Integer)r2.getValue();
            int c=(Integer)c1.getValue()-1,d=(Integer)c2.getValue();
            double limit=Double.parseDouble(threshold.getText().strip());
            var summary=matrix.stats(limit);
            if(a>=b||c>=d)throw new IllegalArgumentException("Invalid viewport");
            epsilon=limit;
            pattern.update(a,b,c,d);
            stats.setText(matrix.rows()+" × "+matrix.columns()+" · "+msg("science.sparse.nonzero")+": "+summary.nonzero()
                    +" · "+msg("science.sparse.density")+": "+String.format(Locale.ROOT,"%.6g%%",summary.density()*100)
                    +" · "+msg("science.sparse.invalid")+": "+summary.invalid());
            var visible=matrix.entries().stream().filter(cell->cell.row()>=a&&cell.row()<b&&cell.column()>=c&&cell.column()<d)
                    .filter(cell->IrkutScientificSparse.visible(cell,limit)).toList();
            var model=new javax.swing.table.AbstractTableModel(){
                @Override public int getRowCount(){return visible.size();}
                @Override public int getColumnCount(){return 3;}
                @Override public String getColumnName(int column){return switch(column){
                    case 0->msg("science.sparse.row");case 1->msg("science.sparse.column");default->msg("science.result.value");};}
                @Override public Object getValueAt(int row,int column){
                    var cell=visible.get(row);
                    return switch(column){case 0->cell.row()+1;case 1->cell.column()+1;default->cell.value();};
                }
                @Override public Class<?> getColumnClass(int column){return column==2?Double.class:Integer.class;}
            };
            var table=new JTable(model);
            table.setAutoCreateRowSorter(true);
            coordinates.removeAll();coordinates.add(new JScrollPane(table),BorderLayout.CENTER);
            coordinates.revalidate();coordinates.repaint();
            error.setText(" ");
        }catch(IllegalArgumentException|java.text.ParseException ex){error.setText(msg("science.sparse.invalid.input")+": "+ex.getMessage());}
    }

    private final class Pattern extends JPanel {
        private int rowStart,rowEnd,columnStart,columnEnd;
        private Rectangle area=new Rectangle();
        private int[] finite,invalid;
        private int width,height;
        private BufferedImage image;
        Pattern(){setToolTipText("");}
        void update(int a,int b,int c,int d) {
            rowStart=a;rowEnd=b;columnStart=c;columnEnd=d;
            image=null;
            repaint();
        }
        private void raster(int w,int h) {
            if(image!=null&&width==w&&height==h)return;
            width=w;height=h;
            int a=rowStart,b=rowEnd,c=columnStart,d=columnEnd;
            finite=new int[width*height];invalid=new int[width*height];
            for(var cell:matrix.entries()){
                if(cell.row()<a||cell.row()>=b||cell.column()<c||cell.column()>=d||!IrkutScientificSparse.visible(cell,epsilon))continue;
                int x=IrkutScientificSparse.bin(cell.column(),c,d-c,width);
                int y=IrkutScientificSparse.bin(cell.row(),a,b-a,height);
                if(Double.isFinite(cell.value()))finite[y*width+x]++;else invalid[y*width+x]++;
            }
            image=new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB);
            int blue=new JBColor(new Color(36,105,182),new Color(120,184,250)).getRGB();
            int orange=new JBColor(new Color(194,89,16),new Color(247,166,84)).getRGB();
            for(int y=0;y<height;y++)for(int x=0;x<width;x++){
                int i=y*width+x;
                image.setRGB(x,y,invalid[i]>0?orange:finite[i]>0?blue:0);
            }
        }
        @Override public String getToolTipText(java.awt.event.MouseEvent e){
            if(!area.contains(e.getPoint())||image==null)return null;
            int x=(int)((long)(e.getX()-area.x)*width/area.width),y=(int)((long)(e.getY()-area.y)*height/area.height);
            int index=y*width+x;
            long rows=rowEnd-rowStart,cols=columnEnd-columnStart;
            long firstRow=rowStart+(y*rows+height-1)/height+1,lastRow=rowStart+((y+1)*rows+height-1)/height;
            long firstCol=columnStart+(x*cols+width-1)/width+1,lastCol=columnStart+((x+1)*cols+width-1)/width;
            return msg("science.grid.rows")+" "+firstRow+"–"+lastRow+" · "+msg("science.grid.columns")+" "+firstCol+"–"+lastCol
                    +" · "+msg("science.sparse.nonzero")+": "+finite[index]+" · "+msg("science.sparse.invalid")+": "+invalid[index];
        }
        @Override protected void paintComponent(Graphics graphics){
            super.paintComponent(graphics);area=new Rectangle();
            if(rowEnd<=rowStart||columnEnd<=columnStart)return;
            Graphics2D g=(Graphics2D)graphics.create();
            try{
                int pad=JBUI.scale(12),w=getWidth()-2*pad,h=getHeight()-2*pad;
                if(w<1||h<1)return;
                double scale=Math.min(w/(double)(columnEnd-columnStart),h/(double)(rowEnd-rowStart));
                int dw=Math.max(1,(int)Math.round((columnEnd-columnStart)*scale)),dh=Math.max(1,(int)Math.round((rowEnd-rowStart)*scale));
                area=new Rectangle(pad+(w-dw)/2,pad+(h-dh)/2,dw,dh);
                raster(Math.min(512,Math.min(dw,columnEnd-columnStart)),Math.min(512,Math.min(dh,rowEnd-rowStart)));
                for(int y=0;y<height;y++)for(int x=0;x<width;x++){
                    int color=image.getRGB(x,y);
                    if(color==0)continue;
                    int px=area.x+(int)(((long)x*dw+width-1)/width),py=area.y+(int)(((long)y*dh+height-1)/height);
                    int ex=area.x+(int)(((long)(x+1)*dw+width-1)/width),ey=area.y+(int)(((long)(y+1)*dh+height-1)/height);
                    g.setColor(new Color(color,true));g.fillRect(px,py,Math.max(1,ex-px),Math.max(1,ey-py));
                }
                g.setColor(getForeground());g.drawRect(area.x,area.y,area.width-1,area.height-1);
            }finally{g.dispose();}
        }
    }
    private static String msg(String key){return IrkutBundle.message(key);}
}
