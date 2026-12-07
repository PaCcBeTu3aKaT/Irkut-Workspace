package org.irkut.idea.resolve;

import com.intellij.openapi.projectRoots.JavaSdk;
import com.intellij.openapi.projectRoots.Sdk;
import com.intellij.psi.JavaPsiFacade;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.search.GlobalSearchScope;
import com.intellij.testFramework.LightProjectDescriptor;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.jetbrains.annotations.NotNull;
import org.irkut.idea.psi.IrkutDeclarationPsi;

import java.util.Map;

public final class IrkutProjectNavigationTest extends BasePlatformTestCase {
    private static final LightProjectDescriptor JAVA_PROJECT = new LightProjectDescriptor() {
        private Sdk sdk;

        @Override
        public @NotNull String getModuleTypeId() {
            return "JAVA_MODULE";
        }

        @Override
        public @NotNull Sdk getSdk() {
            if (sdk == null) {
                sdk = JavaSdk.getInstance().createJdk("Irkut test JDK", System.getProperty("java.home"), false);
            }
            return sdk;
        }
    };

    @Override
    protected LightProjectDescriptor getProjectDescriptor() {
        return JAVA_PROJECT;
    }

    public void testImportedClassAndInheritedMemberAcrossFiles() {
        myFixture.addFileToProject("Основа.irk", """
                модуль основа
                общий класс Основа {
                    общий функция удар(урон целое32) целое32 { вернуть урон }
                }
                """);
        myFixture.addFileToProject("Наследник.irk", """
                модуль герои
                подключить основа.Основа
                общий класс Наследник наследует Основа {
                    общий функция имя() строка { вернуть "Иркут" }
                }
                """);
        PsiFile main = myFixture.configureByText("main.irk", """
                модуль игра
                подключить герои.Наследник
                пусть герой = новый Наследник()
                герой.удар(25)
                """);
        int offset = main.getText().lastIndexOf("удар");
        PsiElement imported = IrkutExtendedResolver.visible(main, offset).get("Наследник");
        assertTrue(imported instanceof IrkutDeclarationPsi);
        Map<String, PsiElement> members = IrkutExtendedResolver.members(main, "герой", offset);
        assertNotNull(members.get("удар"));
        assertNotNull(members.get("имя"));
    }

    public void testInternalTypeNotExposedAcrossModules() {
        myFixture.addFileToProject("Internal.irk", """
                модуль секреты
                внутренний класс Секрет {}
                """);
        PsiFile user = myFixture.configureByText("user.irk", """
                модуль клиент
                подключить секреты.Секрет
                вывести(42)
                """);
        assertNull(IrkutExtendedResolver.visible(user, user.getText().length()).get("Секрет"));
    }

    public void testExplicitJavaImport() {
        assertNotNull("Java SDK тестового проекта не предоставляет java.util.ArrayList",
                JavaPsiFacade.getInstance(getProject()).findClass("java.util.ArrayList",
                        GlobalSearchScope.allScope(getProject())));
        PsiFile main = myFixture.configureByText("java.irk", """
                подключить java.util.ArrayList
                пусть список = новый ArrayList()
                список.add("Иркут")
                """);
        PsiElement javaType = IrkutExtendedResolver.visible(main, main.getText().length()).get("ArrayList");
        assertTrue("Импорт java.util.ArrayList не разрешён: " + javaType, javaType instanceof PsiClass);
        assertEquals("java.util.ArrayList", ((PsiClass) javaType).getQualifiedName());
        assertNotNull(IrkutExtendedResolver.members(main, "список", main.getText().length()).get("add"));
    }
    public void testJavaReturnTypeCompletionAndNavigation() {
        PsiFile file = myFixture.configureByText("java.irk", """
                подключить java.util.ArrayList
                пусть буфер = новый ArrayList()
                пусть итог = буфер.iterator().hasNext()
                """);
        int offset = file.getText().lastIndexOf("hasNext");
        assertTrue(IrkutExtendedResolver.resolve(file, "hasNext", offset) instanceof com.intellij.psi.PsiMethod);
        var declaration = com.intellij.psi.util.PsiTreeUtil.findChildrenOfType(file, IrkutDeclarationPsi.class).stream()
                .filter(d -> "итог".equals(d.getName())).findFirst().orElseThrow();
        var type = org.irkut.idea.types.IrkutTypeSystem.declarationType(declaration);
        assertNotNull(type);
        assertEquals("логическое", type.toString());
    }
}
