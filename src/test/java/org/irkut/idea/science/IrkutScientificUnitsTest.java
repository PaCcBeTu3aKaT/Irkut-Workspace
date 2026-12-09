package org.irkut.idea.science;

import org.irkut.idea.sdk.IrkutSdkCatalog;
import org.junit.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import static org.junit.Assert.*;

public class IrkutScientificUnitsTest {
    @Test public void formatsAllSevenDimensionsWithoutChangingPowers(){
        assertEquals("м · кг · с^-2",IrkutScientificUnitsModel.dimension("[1, 1, -2, 0, 0, 0, 0]"));
        assertEquals("1",IrkutScientificUnitsModel.dimension("[0,0,0,0,0,0,0]"));
        assertEquals("А^2 · К^-1 · моль · кд",IrkutScientificUnitsModel.dimension("[0,0,0,2,-1,1,1]"));
        assertEquals("[invalid]",IrkutScientificUnitsModel.dimension("[invalid]"));
    }

    @Test public void calculatesWithSdkInChildJvm() throws Exception {
        Path temp=Files.createTempDirectory("irkut-units-test-");
        try{
            Path jar=temp.resolve("science.jar");
            try(var out=new JarOutputStream(Files.newOutputStream(jar))){
                for(String name:List.of("Единицы","Единица","Величина","Размерность")){
                    String path="иркут/физика/"+name+".class";
                    try(var in=getClass().getResourceAsStream("/"+path)){
                        assertNotNull(in);out.putNextEntry(new JarEntry(path));in.transferTo(out);out.closeEntry();
                    }
                }
            }
            var catalog=IrkutSdkCatalog.read(List.of(jar));
            var names=IrkutScientificUnitsModel.names(catalog);
            assertTrue(names.containsAll(List.of("МЕТР","КИЛОМЕТР","km","ЦЕЛЬСИЙ","ПЕРЕПАД_ЦЕЛЬСИЙ","СЕКУНДА")));
            assertFalse(names.contains("OTHER"));
            assertTrue(IrkutScientificUnitsModel.names(IrkutSdkCatalog.empty()).isEmpty());
            String jdk=System.getProperty("irkut.science.test.java.home",System.getProperty("java.home"));
            try(var session=IrkutScientificSession.openUnits(catalog,jdk)){
                var converted=session.units("CONVERT","km",2,"",0,"МЕТР",1);
                assertEquals(2000,converted.converted(),0);
                assertEquals(2000,converted.si(),0);
                assertEquals("м",converted.symbol());
                assertEquals("[1, 0, 0, 0, 0, 0, 0]",converted.dimension());
                assertTrue(converted.hasTarget());
                var speed=session.units("DIVIDE","МЕТР",6,"СЕКУНДА",2,"",1);
                assertEquals(3,speed.si(),0);
                assertEquals("м · с^-1",IrkutScientificUnitsModel.dimension(speed.dimension()));
                assertFalse(speed.hasTarget());
                var sum=session.units("ADD","ЦЕЛЬСИЙ",20,"ПЕРЕПАД_ЦЕЛЬСИЙ",10,"ЦЕЛЬСИЙ",1);
                assertEquals(30,sum.converted(),1e-10);
                assertTrue(sum.absolute());
                var delta=session.units("SUBTRACT","ЦЕЛЬСИЙ",20,"ЦЕЛЬСИЙ",10,"ПЕРЕПАД_ЦЕЛЬСИЙ",1);
                assertEquals(10,delta.converted(),1e-10);
                assertFalse(delta.absolute());
                assertThrows(IllegalArgumentException.class,()->session.units("CONVERT","МЕТР",1,"",0,"СЕКУНДА",1));
                assertThrows(IllegalArgumentException.class,()->session.units("ADD","ЦЕЛЬСИЙ",20,"ЦЕЛЬСИЙ",10,"",1));
                assertThrows(IllegalArgumentException.class,()->session.units("CONVERT","ЦЕЛЬСИЙ",20,"",0,"ПЕРЕПАД_ЦЕЛЬСИЙ",1));
                assertThrows(IllegalArgumentException.class,()->session.units("CONVERT","ЦЕЛЬСИЙ",-274,"",0,"ЦЕЛЬСИЙ",1));
                assertThrows(IllegalArgumentException.class,()->session.units("DIVIDE","МЕТР",2,"СЕКУНДА",0,"",1));
                assertThrows(IllegalArgumentException.class,()->session.units("CONVERT","OTHER",1,"",0,"МЕТР",1));
                assertThrows(IllegalArgumentException.class,()->session.units("POWER","МЕТР",2,"",0,"",17));
                assertEquals(4,session.units("POWER","МЕТР",2,"",0,"",2).si(),0);
                assertEquals(6,session.units("MULTIPLY","МЕТР",2,"МЕТР",3,"",1).si(),0);
            }
        }finally{
            try(var files=Files.walk(temp)){
                for(Path p:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);
            }
        }
    }
}
