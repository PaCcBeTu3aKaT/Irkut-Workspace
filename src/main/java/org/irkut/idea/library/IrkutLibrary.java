package org.irkut.idea.library;

import org.irkut.idea.types.IrkutType;
import org.irkut.idea.types.IrkutTypeSystem;
import java.util.*;

public final class IrkutLibrary {
    public record Member(String name, boolean isStatic, List<String> parameters, String result) {
        public String signature() { return name + "(" + String.join(", ", parameters) + ") " + result; }
    }
    public record LibraryClass(String qualifiedName, List<String> generics, List<Member> members) {
        public String name() { return qualifiedName.substring(qualifiedName.lastIndexOf('.') + 1); }
        public String module() { return qualifiedName.substring(0, qualifiedName.lastIndexOf('.')); }
        public boolean imported(List<String> imports) { return imports.contains(qualifiedName) || imports.contains(module() + ".*"); }
    }
    private static final Map<String, LibraryClass> CLASSES = new LinkedHashMap<>();
    static {
        add("коллекции.Список", "T", "получить|целое32|T", "добавить|T|ничего", "установить|целое32,T|ничего", "удалить|целое32|T", "удалить_по_индексу|целое32|T", "размер||целое32", "пустой||логическое", "содержит|T|логическое", "очистить||ничего");
        add("коллекции.Массив", "T", "размер||целое32", "получить|целое32|T", "установить|целое32,T|ничего");
        add("коллекции.Словарь", "K,V", "положить|K,V|ничего", "установить|K,V|ничего", "найти|K|V?", "получить|K|V", "удалить|K|V", "содержит_ключ|K|логическое", "размер||целое32", "пустой||логическое", "очистить||ничего");
        add("коллекции.Множество", "T", "добавить|T|логическое", "содержит|T|логическое", "удалить|T|логическое", "размер||целое32", "пустое||логическое", "очистить||ничего");
        add("текст.Текст", "", "*длина|строка|целое32", "*длина_utf16|строка|целое32", "*обрезать|строка|строка", "*содержит|строка,строка|логическое", "*начинается_с|строка,строка|логическое", "*заканчивается_на|строка,строка|логическое", "*заменить|строка,строка,строка|строка", "*разделить|строка,строка|Список<строка>", "*целое32_из|строка|целое32", "*целое64_из|строка|целое64", "*дробное64_из|строка|дробное64");
        add("математика.Математика", "", "*корень|дробное64|дробное64", "*модуль|целое32|целое32", "*модуль|дробное64|дробное64", "*минимум|целое32,целое32|целое32", "*максимум|целое32,целое32|целое32", "*сложить_точно|целое32,целое32|целое32");
        add("математика.Случайный", "", "целое_от_до|целое32,целое32|целое32");
        add("время.ДатаВремя", "", "*сейчас||ДатаВремя", "*из_момента|строка,строка|ДатаВремя", "момент||строка", "часовой_пояс||строка");
        add("время.Длительность", "", "*из_миллисекунд|целое64|Длительность", "миллисекунд||целое64");
        add("консоль.Консоль", "", "*прочитать_строку||строка?");
        add("основа.Аргументы", "", "*получить||Массив<строка>");
        add("основа.Проверки", "", "*проверить_не_пусто|T|T");
        add("файлы.Файлы", "", "*прочитать_текст|строка|строка", "*записать_текст|строка,строка|ничего", "*открыть_чтение|строка|Чтение", "*открыть_запись|строка|Запись");
        add("файлы.Запись", "", "записать|строка|ничего", "записать_строку|строка|ничего", "close||ничего");
        add("файлы.Чтение", "", "прочитать_строку||строка?", "close||ничего");
        add("числа.Преобразования", "", "*целое32|целое64|целое32", "*целое32|дробное64|целое32", "*целое32|дробное32|целое32", "*целое32|строка|целое32", "*целое64|дробное64|целое64", "*целое64|дробное32|целое64", "*целое64|строка|целое64", "*дробное32|строка|дробное32", "*дробное64|строка|дробное64", "*байт|целое32|байт", "*байт|целое64|байт", "*байт|дробное32|байт", "*байт|дробное64|байт", "*байт|строка|байт", "*целое16|целое32|целое16", "*целое16|целое64|целое16", "*целое16|дробное32|целое16", "*целое16|дробное64|целое16", "*целое16|строка|целое16", "*символ|целое32|символ", "*символ|целое64|символ", "*символ|дробное32|символ", "*символ|дробное64|символ", "*символ|строка|символ");
        for (String name : List.of("АрифметическаяОшибка", "НетТакогоКлюча", "ОшибкаВводаВывода", "ОшибкаГраниц", "ОшибкаПустогоЗначения", "ОшибкаФормата")) add("ошибки." + name, "");
    }
    private IrkutLibrary() {}
    private static void add(String path, String generics, String... definitions) {
        List<Member> members = new ArrayList<>();
        for (String definition : definitions) {
            String[] parts = definition.split("\\|", -1);
            boolean stat = parts[0].startsWith("*");
            members.add(new Member(stat ? parts[0].substring(1) : parts[0], stat,
                    parts[1].isEmpty() ? List.of() : List.of(parts[1].split(",")), parts[2]));
        }
        LibraryClass clazz = new LibraryClass("иркут." + path, generics.isEmpty() ? List.of() : List.of(generics.split(",")), List.copyOf(members));
        CLASSES.put(clazz.name(), clazz);
    }
    public static Collection<LibraryClass> classes() { return Collections.unmodifiableCollection(CLASSES.values()); }
    public static LibraryClass find(String name) {
        if (name == null) return null;
        LibraryClass simple = CLASSES.get(name);
        if (simple != null) return simple;
        return CLASSES.values().stream().filter(c -> c.qualifiedName().equals(name)).findFirst().orElse(null);
    }
    public static List<Member> members(IrkutType receiver, boolean stat) {
        if (receiver == null) return List.of();
        LibraryClass clazz = find(receiver.name());
        if (clazz == null) return List.of();
        Map<String, IrkutType> bindings = bindings(clazz, receiver);
        return clazz.members().stream().filter(m -> m.isStatic() == stat)
                .map(m -> new Member(m.name(), m.isStatic(), m.parameters().stream()
                        .map(t -> specialized(t, bindings)).toList(), specialized(m.result(), bindings))).toList();
    }
    private static String specialized(String text, Map<String, IrkutType> bindings) {
        IrkutType type = IrkutTypeSystem.parseType(text);
        return type == null ? text : type.substitute(bindings).toString();
    }
    private static Map<String, IrkutType> bindings(LibraryClass clazz, IrkutType receiver) {
        Map<String, IrkutType> bindings = new HashMap<>();
        if (clazz.generics().size() == receiver.arguments().size()) {
            for (int i = 0; i < clazz.generics().size(); i++) bindings.put(clazz.generics().get(i), receiver.arguments().get(i));
        }
        return bindings;
    }
    public static IrkutType call(IrkutType receiver, boolean stat, String name, List<IrkutType> args) {
        if (receiver == null || args == null || args.stream().anyMatch(Objects::isNull)) return null;
        LibraryClass clazz = find(receiver.name());
        if (clazz == null) return null;
        Map<String, IrkutType> bindings = bindings(clazz, receiver);
        List<Member> candidates = clazz.members().stream().filter(m -> m.isStatic() == stat && m.name().equals(name) && m.parameters().size() == args.size()).toList();
        IrkutType result = null;
        for (Member m : candidates) {
            Map<String, IrkutType> local = new HashMap<>(bindings);
            if (clazz.name().equals("Проверки") && name.equals("проверить_не_пусто")) local.put("T", args.getFirst().required());
            boolean matches = true;
            for (int i = 0; i < args.size(); i++) {
                IrkutType param = IrkutTypeSystem.parseType(m.parameters().get(i));
                if (param == null) { matches = false; break; }
                param = param.substitute(local);
                IrkutType arg = args.get(i);
                if (!param.equals(arg) && !(param.name().equals("целое64") && arg.name().equals("целое32") && !arg.nullable())
                        && !(param.nullable() && param.required().equals(arg))) { matches = false; break; }
            }
            if (!matches) continue;
            IrkutType type = IrkutTypeSystem.parseType(m.result());
            if (type == null) continue;
            type = type.substitute(local);
            if (hasUnbound(type)) continue;
            if (result != null && !result.equals(type)) return null;
            result = type;
        }
        return result;
    }
    private static boolean hasUnbound(IrkutType t) {
        return Set.of("T", "K", "V").contains(t.name()) || t.arguments().stream().anyMatch(IrkutLibrary::hasUnbound);
    }
}
