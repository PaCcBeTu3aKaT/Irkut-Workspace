package org.irkut.idea.science;

import org.irkut.idea.sdk.IrkutSdkCatalog;
import java.util.Comparator;
import java.util.List;

final class IrkutScientificUnitsModel {
    private static final String[] BASE={"м","кг","с","А","К","моль","кд"};
    enum Operation { CONVERT,ADD,SUBTRACT,MULTIPLY,DIVIDE,POWER;
        boolean binary(){return this==ADD||this==SUBTRACT||this==MULTIPLY||this==DIVIDE;}
    }

    private IrkutScientificUnitsModel(){}

    static List<String> names(IrkutSdkCatalog.Catalog catalog){
        var type=catalog.types().get(IrkutScientificWire.UNITS_OWNER);
        if(type==null||!catalog.artifacts().contains(type.artifact()))return List.of();
        return type.members().stream().filter(m->m.kind().equals("field")&&m.isStatic()
                &&m.descriptor().equals("Lиркут/физика/Единица;"))
                .map(IrkutSdkCatalog.Member::name).distinct()
                .sorted(Comparator.<String,Boolean>comparing(s->s.codePoints().noneMatch(c->Character.UnicodeScript.of(c)==Character.UnicodeScript.CYRILLIC))
                        .thenComparing(Comparator.naturalOrder())).toList();
    }

    static String dimension(String text){
        if(!text.startsWith("[")||!text.endsWith("]"))return text;
        String[] parts=text.substring(1,text.length()-1).split(",",-1);
        if(parts.length!=7)return text;
        var result=new StringBuilder();
        try{
            for(int i=0;i<parts.length;i++){
                int exponent=Integer.parseInt(parts[i].strip());
                if(exponent==0)continue;
                if(!result.isEmpty())result.append(" · ");
                result.append(BASE[i]);
                if(exponent!=1)result.append('^').append(exponent);
            }
        }catch(NumberFormatException ex){return text;}
        return result.isEmpty()?"1":result.toString();
    }
}
