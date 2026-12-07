package org.irkut.idea.color;

import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import java.text.ParseException;

final class IrkutColorAlphaControls {
    final JSlider slider = new JSlider(0, 255, 255);
    final JSpinner number = new JSpinner(new SpinnerNumberModel(255, 0, 255, 1));
    private boolean syncing;

    IrkutColorAlphaControls(Runnable changed) {
        slider.addChangeListener(e -> {
            if (syncing) return;
            syncing = true;
            try { number.setValue(slider.getValue()); }
            finally { syncing = false; }
            changed.run();
        });
        number.addChangeListener(e -> {
            if (syncing) return;
            syncing = true;
            try { slider.setValue((Integer)number.getValue()); }
            finally { syncing = false; }
            changed.run();
        });
    }

    int value() { return slider.getValue(); }
    void setValue(int value) {
        slider.setValue(value);
        if (number.getEditor() instanceof JSpinner.DefaultEditor editor) editor.getTextField().setValue(slider.getValue());
    }
    void commit() throws ParseException { number.commitEdit(); }
}
