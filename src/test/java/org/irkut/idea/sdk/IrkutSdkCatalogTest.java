package org.irkut.idea.sdk;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.Assert.*;

public class IrkutSdkCatalogTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void metadataAndPrefixSearch() throws IOException {
        Path root = temp.newFolder().toPath();
        Path compiler = root.resolve("dist/irkut-compiler.jar");
        Files.createDirectories(compiler.getParent());
        jar(compiler, null, null);
        Path library = root.resolve("libraries/base/jars/irkut-base-core.jar");
        Files.createDirectories(library.getParent());
        jar(library, "META-INF/irkut/api.json", """
                {"schemaVersion":1,"modules":[{"types":[
                  {"qualifiedName":"иркут.цвета.Палитра","package":"иркут.цвета","simpleName":"Палитра","modifiers":["public"],
                   "members":[{"name":"создать","kind":"method","flags":["public","static"],"parameters":[],"returnDisplayType":"Палитра","descriptor":"()V"}]},
                  {"qualifiedName":"иркут.цвета.Внутренний","package":"иркут.цвета","simpleName":"Внутренний","modifiers":["public"],"irkutMetadata":{"moduleInternal":true}},
                  {"qualifiedName":"иркут.цвета.Скрытый","package":"иркут.цвета","simpleName":"Скрытый","modifiers":[]}
                ]}]}
                """.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertEquals(List.of(compiler, library), IrkutSdkCatalog.discover(compiler));
        var catalog = IrkutSdkCatalog.read(IrkutSdkCatalog.discover(compiler));
        assertTrue(catalog.hasTarget("иркут.цвета.Палитра"));
        assertTrue(catalog.hasTarget("иркут.цвета.*"));
        assertFalse(catalog.hasTarget("иркут.цвета.Внутренний"));
        assertFalse(catalog.hasTarget("иркут.цвета.Скрытый"));
        assertEquals(List.of("цвета"), catalog.importChildren("иркут", "цв"));
        assertEquals(List.of("Палитра"), catalog.importChildren("иркут.цвета", "Па"));
        assertTrue(catalog.types().get("иркут.цвета.Палитра").members().getFirst().isStatic());
    }

    @Test public void classFileWithoutMetadataDoesNotRequireLoading() throws IOException {
        Path root = temp.newFolder().toPath();
        Path library = root.resolve("irkut-science-core.jar");
        byte[] bytes;
        try (var input = getClass().getResourceAsStream("/иркут/пример/Образец.class")) {
            assertNotNull(input);
            bytes = input.readAllBytes();
        }
        bytes[6] = 0;
        bytes[7] = 71;
        jar(library, "иркут/пример/Образец.class", bytes);
        var catalog = IrkutSdkCatalog.read(List.of(library));
        var type = catalog.types().get("иркут.пример.Образец");
        assertNotNull(type);
        assertFalse(type.metadata());
        assertTrue(type.members().stream().anyMatch(m -> m.name().equals("значение") && m.descriptor().equals("()I")));
        assertFalse(type.members().stream().anyMatch(m -> m.name().equals("скрытый")));
    }

    @Test public void discoversUnnamedLibrariesWithoutCompilerAndTracksRemoval() throws IOException {
        Path root = temp.newFolder().toPath();
        Path folder = root.resolve("sdk-packs/new/nested/runtime");
        Files.createDirectories(folder);
        Path library = folder.resolve("arbitrary-name.jar");
        String json = """
                {"schemaVersion":1,"modules":[{"types":[{"qualifiedName":"иркут.новое.Проба","package":"иркут.новое","simpleName":"Проба","modifiers":["public"],"members":[]}]}]}
                """;
        jar(library, "META-INF/irkut/api.json", json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Path external = folder.resolve("foreign.jar");
        jar(external, null, null);
        assertEquals(root, IrkutSdkRootLocator.find(null, root.toString()));
        var index = new IrkutSdkIndex();
        var first = index.refresh(root);
        assertEquals(List.of(library), first.artifacts());
        assertTrue(first.hasTarget("иркут.новое.Проба"));
        assertSame(first, index.refresh(root));
        Files.delete(library);
        assertFalse(index.refresh(root).hasTarget("иркут.новое.Проба"));
        jar(library, "META-INF/irkut/api.json", json.replace("Проба", "НовыйТип").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertTrue(index.refresh(root).hasTarget("иркут.новое.НовыйТип"));
        assertTrue(index.refresh(null).types().isEmpty());
    }

    @Test public void invalidArchiveDoesNotStopOtherLibraries() throws IOException {
        Path root = temp.newFolder().toPath();
        Path broken = root.resolve("irkut-broken.jar");
        Files.writeString(broken, "not a jar");
        Path good = root.resolve("irkut-good.jar");
        jar(good, null, null);
        var result = IrkutSdkCatalog.read(List.of(broken, good));
        assertEquals(List.of(good), result.artifacts());
        assertFalse(result.problems().isEmpty());
    }

    private static void jar(Path path, String entry, byte[] bytes) throws IOException {
        try (var out = new JarOutputStream(Files.newOutputStream(path))) {
            if (entry != null) {
                out.putNextEntry(new JarEntry(entry));
                out.write(bytes);
                out.closeEntry();
            }
        }
    }
}
