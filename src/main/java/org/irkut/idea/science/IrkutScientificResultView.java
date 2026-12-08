package org.irkut.idea.science;

import com.intellij.ui.JBColor;
import com.intellij.util.ui.JBUI;
import org.irkut.idea.ui.IrkutBundle;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;

final class IrkutScientificResultView extends JTabbedPane {
    private final JTextArea text = new JTextArea(8,48);
    private final String returnName;

    IrkutScientificResultView(String returnName) {
        this.returnName = returnName;
        text.setEditable(false);
        addTab(msg("science.result.text"),new JScrollPane(text));
    }

    void reset(String value) {
        while(getTabCount()>1) removeTabAt(1);
        text.setText(value);
        text.setCaretPosition(0);
        setSelectedIndex(0);
    }

    void showValue(Object value, String formatted) {
        reset(formatted);
        if (value instanceof double[][] encoded && returnName.equals("иркут.математика.Тензор")) {
            try {
                var tensor = new IrkutScientificTensor(encoded);
                addTab(msg("science.tensor.slice"), new IrkutScientificTensorView(tensor));
            } catch (IllegalArgumentException ex) {
                addTab(msg("science.tensor.slice"), new JLabel(ex.getMessage()));
            }
        } else if (value instanceof double[][] matrix) {
            int columns=0;
            for (double[] row:matrix) columns=Math.max(columns,row.length);
            if (matrix.length==0 || columns==0) return;
            final int width=columns;
            addTab(msg("science.result.table"),table(matrix.length,width,(r,c)->c<matrix[r].length?matrix[r][c]:null));
            addTab(msg("science.result.heatmap"),new Heatmap(matrix,width));
            try {
                addTab(msg("science.sparse.pattern"), new IrkutScientificSparseView(IrkutScientificSparse.dense(matrix)));
            } catch (IllegalArgumentException ignored) {
            }
        } else if (value instanceof double[] vector && vector.length>0) {
            addTab(msg("science.result.table"),table(vector.length,1,(r,c)->vector[r]));
            if (returnName.equals("иркут.математика.Комплексное") && vector.length==2) {
                addTab(msg("science.result.complex"),new Plane(vector[0],vector[1],true));
            } else if (returnName.equals("иркут.математика.Вектор") && vector.length==2) {
                addTab(msg("science.result.vector"),new Plane(vector[0],vector[1],false));
            } else {
                var plot=new IrkutScientificPlot();
                var points=new java.util.ArrayList<IrkutScientificData.Point>(vector.length);
                for(int i=0;i<vector.length;i++) points.add(new IrkutScientificData.Point(i+1,vector[i]));
                plot.update(java.util.List.of(new IrkutScientificData.Series(0,points,
                        new IrkutScientificData.Statistics(0,0,Double.NaN,Double.NaN,Double.NaN,Double.NaN))),
                        msg("science.result.index"),msg("science.result.value"),false);
                addTab(msg("science.result.series"),plot);
            }
        } else if (value instanceof int[] vector && vector.length>0) {
            addTab(msg("science.result.table"),table(vector.length,1,(r,c)->vector[r]));
        }
        if (getTabCount()>1) setSelectedIndex(1);
    }

    private interface Cell { Object at(int row,int column); }

    private static JPanel table(int rows,int columns,Cell cell) {
        int visibleRows=Math.min(rows,4096),visibleColumns=Math.min(columns,128);
        var model=new javax.swing.table.AbstractTableModel() {
            @Override public int getRowCount(){return visibleRows;}
            @Override public int getColumnCount(){return visibleColumns+1;}
            @Override public String getColumnName(int c){return c==0?"#":Integer.toString(c);}
            @Override public Object getValueAt(int r,int c){return c==0?r+1:cell.at(r,c-1);}
        };
        var table=new JTable(model);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.setCellSelectionEnabled(true);
        var panel=new JPanel(new BorderLayout());
        panel.add(new JScrollPane(table),BorderLayout.CENTER);
        if(visibleRows!=rows || visibleColumns!=columns)
            panel.add(new JLabel(msg("science.result.preview")+" "+visibleRows+" × "+visibleColumns+" / "+rows+" × "+columns),BorderLayout.SOUTH);
        return panel;
    }

    static double normalized(double value,double min,double max) {
        if(!Double.isFinite(value)||!Double.isFinite(min)||!Double.isFinite(max)) return Double.NaN;
        if(min==max) return .5;
        double span=max-min;
        double result;
        if(Double.isFinite(span)) result=(value-min)/span;
        else {
            double scale=Math.max(Math.abs(min),Math.abs(max));
            result=(value/scale-min/scale)/(max/scale-min/scale);
        }
        return Math.max(0,Math.min(1,result));
    }

    private static Color heat(double fraction) {
        if(!Double.isFinite(fraction)) return new Color(120,120,120);
        int r=(int)Math.round(20+235*fraction);
        int g=(int)Math.round(38+190*fraction);
        int b=(int)Math.round(90+55*fraction);
        return new Color(r,g,b);
    }

    private static final class Heatmap extends JPanel {
        private final BufferedImage image;
        private final double minimum, maximum;
        private final int rows,columns;
        private Rectangle area = new Rectangle();
        private final double[][] data;

        Heatmap(double[][] matrix,int width) {
            data=matrix; rows=matrix.length; columns=width;
            double lo=Double.POSITIVE_INFINITY,hi=Double.NEGATIVE_INFINITY;
            for(double[] row:matrix) for(double v:row) if(Double.isFinite(v)) {
                lo=Math.min(lo,v); hi=Math.max(hi,v);
            }
            minimum=lo; maximum=hi;
            int w=Math.min(columns,1024),h=Math.min(rows,1024);
            image=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
            for(int y=0;y<h;y++) for(int x=0;x<w;x++){
                int r=(int)((long)y*rows/h), c=(int)((long)x*columns/w);
                double v=c<matrix[r].length?matrix[r][c]:Double.NaN;
                image.setRGB(x,y,heat(normalized(v,minimum,maximum)).getRGB());
            }
            setToolTipText("");
        }

        @Override public String getToolTipText(java.awt.event.MouseEvent e) {
            if(!area.contains(e.getPoint())) return null;
            int py=(int)((long)(e.getY()-area.y)*image.getHeight()/area.height);
            int px=(int)((long)(e.getX()-area.x)*image.getWidth()/area.width);
            int row=(int)((long)py*rows/image.getHeight());
            int col=(int)((long)px*columns/image.getWidth());
            return "["+(row+1)+", "+(col+1)+"] = "+(col<data[row].length?Double.toString(data[row][col]):"—");
        }

        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g=(Graphics2D)graphics.create();
            try {
                int pad=JBUI.scale(12),legend=JBUI.scale(56);
                int w=getWidth()-2*pad,h=getHeight()-2*pad-legend;
                area=new Rectangle();
                if(w<1||h<1) return;
                double scale=Math.min(w/(double)columns,h/(double)rows);
                int dw=Math.max(1,(int)Math.round(columns*scale)),dh=Math.max(1,(int)Math.round(rows*scale));
                area=new Rectangle(pad+(w-dw)/2,pad+(h-dh)/2,dw,dh);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g.drawImage(image,area.x,area.y,area.width,area.height,null);
                g.setColor(getForeground());
                g.drawRect(area.x,area.y,area.width-1,area.height-1);
                int y=getHeight()-legend+JBUI.scale(4),bar=JBUI.scale(12);
                for(int i=0;i<w;i++){g.setColor(heat(i/(double)Math.max(1,w-1)));g.drawLine(pad+i,y,pad+i,y+bar);}
                g.setColor(getForeground());
                String left=Double.isFinite(minimum)?Double.toString(minimum):"—";
                String right=Double.isFinite(maximum)?Double.toString(maximum):"—";
                g.drawString(left,pad,y+bar+JBUI.scale(15));
                g.drawString(right,pad+w-g.getFontMetrics().stringWidth(right),y+bar+JBUI.scale(15));
                String sampled=columns>image.getWidth()||rows>image.getHeight()?" · "+msg("science.result.sampled"):"";
                g.drawString(rows+" × "+columns+" · "+msg("science.result.nonfinite")+sampled,pad,getHeight()-JBUI.scale(5));
            } finally {g.dispose();}
        }
    }

    private static final class Plane extends JPanel {
        private final double x,y;
        private final boolean complex;
        Plane(double x,double y,boolean complex){this.x=x;this.y=y;this.complex=complex;}
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g=(Graphics2D)graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                int cx=getWidth()/2,cy=(getHeight()-JBUI.scale(44))/2;
                int radius=Math.min(cx,cy)-JBUI.scale(30);
                if(radius<=0)return;
                g.setColor(getForeground());
                g.drawLine(cx-radius,cy,cx+radius,cy);g.drawLine(cx,cy-radius,cx,cy+radius);
                g.drawString(complex?"Re":"X",cx+radius+2,cy);
                g.drawString(complex?"Im":"Y",cx+2,cy-radius-2);
                if(Double.isFinite(x)&&Double.isFinite(y)){
                    double scale=Math.max(Math.abs(x),Math.abs(y));
                    if(scale==0)scale=1;
                    int tick=(int)Math.round(radius*.85);
                    g.drawLine(cx-tick,cy-3,cx-tick,cy+3);g.drawLine(cx+tick,cy-3,cx+tick,cy+3);
                    g.drawLine(cx-3,cy-tick,cx+3,cy-tick);g.drawLine(cx-3,cy+tick,cx+3,cy+tick);
                    g.drawString(msg("science.result.scale")+": ±"+scale,JBUI.scale(8),getHeight()-JBUI.scale(24));
                    int px=cx+(int)Math.round(x/scale*tick),py=cy-(int)Math.round(y/scale*tick);
                    g.setColor(new JBColor(new Color(38,104,170),new Color(126,181,244)));
                    g.setStroke(new BasicStroke(JBUI.scale(2f)));
                    g.drawLine(cx,cy,px,py);
                    if(px!=cx||py!=cy){
                        double a=Math.atan2(py-cy,px-cx),l=JBUI.scale(9);
                        g.drawLine(px,py,px-(int)Math.round(l*Math.cos(a-.45)),py-(int)Math.round(l*Math.sin(a-.45)));
                        g.drawLine(px,py,px-(int)Math.round(l*Math.cos(a+.45)),py-(int)Math.round(l*Math.sin(a+.45)));
                    }
                    g.fillOval(px-3,py-3,6,6);
                }
                g.setColor(getForeground());
                String label=(complex?"Re = ":"X = ")+x+"; "+(complex?"Im = ":"Y = ")+y;
                g.drawString(label,JBUI.scale(8),getHeight()-JBUI.scale(8));
            } finally {g.dispose();}
        }
    }

    private static String msg(String key){return IrkutBundle.message(key);}
}
