package org.irkut.idea.science;

import org.junit.Test;
import java.nio.file.Path;
import java.util.List;
import static org.junit.Assert.*;

public class IrkutScientificMatrixOperationsTest {
    @Test public void allPresetsMatchProtocolAndInputTypes() {
        for(var op:IrkutScientificMatrixOperations.Operation.values()){
            var sig=IrkutScientificWire.inputSignature(op.owner,op.descriptor,op.instance);
            assertEquals(op.labels.size(),sig.parameterCount());
            assertEquals(op.initial.size(),sig.parameterCount());
            for(int i=0;i<sig.parameterCount();i++)
                assertNotNull(IrkutScientificValues.parse(sig.parameterType(i),op.initial.get(i)));
        }
    }
    @Test public void resolvesExactOverloadAndInvocationKind() {
        var op=IrkutScientificMatrixOperations.Operation.DETERMINANT;
        var path=Path.of("science.jar");
        var wrong=new IrkutScientificTypedSdk.Function(op.owner,op.method,"(Lиркут/математика/Матрица;)D",path);
        var wrongKind=new IrkutScientificTypedSdk.Function(op.owner,op.method,op.descriptor,path,true);
        var correct=new IrkutScientificTypedSdk.Function(op.owner,op.method,op.descriptor,path);
        assertNull(op.resolve(List.of(wrong,wrongKind)));
        assertEquals(correct,op.resolve(List.of(wrong,wrongKind,correct)));
    }
}
