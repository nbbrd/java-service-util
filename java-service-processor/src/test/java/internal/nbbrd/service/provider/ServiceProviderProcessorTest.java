/*
 * Copyright 2019 National Bank of Belgium
 *
 * Licensed under the EUPL, Version 1.1 or - as soon they will be approved
 * by the European Commission - subsequent versions of the EUPL (the "Licence");
 * You may not use this work except in compliance with the Licence.
 * You may obtain a copy of the Licence at:
 *
 * http://ec.europa.eu/idabc/eupl
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the Licence is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the Licence for the specific language governing permissions and
 * limitations under the Licence.
 */
package internal.nbbrd.service.provider;

import static _test.Compilations.*;
import static com.google.testing.compile.JavaFileObjects.forResource;
import static com.google.testing.compile.JavaFileObjects.forSourceLines;
import static io.toolisticon.cute.JavaFileObjectUtils.readFromString;
import static javax.tools.StandardLocation.CLASS_OUTPUT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.InstanceOfAssertFactories.*;
import static org.assertj.core.groups.Tuple.tuple;

import _test.Compilations;
import com.google.testing.compile.Compilation;
import com.google.testing.compile.Compiler;
import io.toolisticon.cute.CompileTestBuilder;
import io.toolisticon.cute.CompileTestBuilderApi;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.file.Paths;
import java.util.ServiceLoader;
import javax.annotation.processing.Processor;
import javax.tools.Diagnostic;
import javax.tools.JavaFileObject;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnJre;
import org.junit.jupiter.api.condition.JRE;

/**
 * @author Philippe Charles
 */
public class ServiceProviderProcessorTest {

    @Test
    public void testRegistration() {
        assertThat(ServiceLoader.load(Processor.class)).hasAtLeastOneElementOfType(ServiceProviderProcessor.class);
    }

    @Test
    public void testWithoutAnnotation() {
        Compilation compilation = compile(forResource("provider/WithoutAnnotation.java"));

        assertThat(compilation).has(succeeded());
    }

    @Test
    public void testWithAnnotation() {
        Compilation compilation = compile(forResource("provider/WithAnnotation.java"));

        assertThat(compilation).has(succeeded());

        assertThat(compilation)
                .extracting(Compilation::generatedFiles, JAVA_FILE_OBJECTS)
                .filteredOn(fileNamed("/CLASS_OUTPUT/META-INF/services/provider.WithAnnotation$HelloService"))
                .singleElement()
                .extracting(Compilations::contentsAsUtf8StringList, LIST)
                .containsExactlyInAnyOrder("provider.WithAnnotation$Provider1", "provider.WithAnnotation$Provider2");
    }

    @Test
    public void testWithRepeatedAnnotation() {
        Compilation compilation = compile(forResource("provider/WithRepeatedAnnotation.java"));

        assertThat(compilation).has(succeeded());

        assertThat(compilation)
                .extracting(Compilation::generatedFiles, JAVA_FILE_OBJECTS)
                .filteredOn(fileNamed("/CLASS_OUTPUT/META-INF/services/WithRepeatedAnnotation$HelloService"))
                .singleElement()
                .extracting(Compilations::contentsAsUtf8StringList, LIST)
                .containsExactlyInAnyOrder(
                        "WithRepeatedAnnotation$SimpleProvider", "WithRepeatedAnnotation$MultiProvider");

        assertThat(compilation)
                .extracting(Compilation::generatedFiles, JAVA_FILE_OBJECTS)
                .filteredOn(fileNamed("/CLASS_OUTPUT/META-INF/services/WithRepeatedAnnotation$SomeService"))
                .singleElement()
                .extracting(Compilations::contentsAsUtf8StringList, LIST)
                .containsExactlyInAnyOrder("WithRepeatedAnnotation$MultiProvider");
    }

    @Test
    public void testMissingImplementation() {
        JavaFileObject file = forResource("provider/MissingImplementation.java");
        Compilation compilation = compile(file);

        assertThat(compilation).has(failed());

        assertThat(compilation)
                .extracting(Compilation::errors, DIAGNOSTICS)
                .hasSize(1)
                .extracting(Compilations::getDefaultMessage, Diagnostic::getSource, Diagnostic::getLineNumber)
                .containsOnly(tuple(
                        "Provider 'MissingImplementation.Provider2' doesn't extend nor implement service 'MissingImplementation.HelloService'",
                        file,
                        14L));
    }

    @Test
    public void testStaticInnerClass() {
        JavaFileObject file = forResource("provider/StaticInnerClass.java");
        Compilation compilation = compile(file);

        assertThat(compilation).has(failed());

        assertThat(compilation)
                .extracting(Compilation::errors, DIAGNOSTICS)
                .hasSize(1)
                .extracting(Compilations::getDefaultMessage, Diagnostic::getSource, Diagnostic::getLineNumber)
                .containsOnly(tuple("Provider 'StaticInnerClass.Provider2' must be static inner class", file, 14L));
    }

    @Test
    public void testAbstractClass() {
        JavaFileObject file = forResource("provider/AbstractClass.java");
        Compilation compilation = compile(file);

        assertThat(compilation).has(failed());

        assertThat(compilation)
                .extracting(Compilation::errors, DIAGNOSTICS)
                .hasSize(1)
                .extracting(Compilations::getDefaultMessage, Diagnostic::getSource, Diagnostic::getLineNumber)
                .containsOnly(tuple("Provider 'AbstractClass.Provider2' must not be abstract", file, 14L));
    }

    @Test
    public void testPublicNoArgumentConstructor() {
        JavaFileObject file = forResource("provider/PublicNoArgumentConstructor.java");
        Compilation compilation = compile(file);

        assertThat(compilation).has(failed());

        assertThat(compilation)
                .extracting(Compilation::errors, DIAGNOSTICS)
                .hasSize(1)
                .extracting(Compilations::getDefaultMessage, Diagnostic::getSource, Diagnostic::getLineNumber)
                .containsOnly(tuple(
                        "Provider 'PublicNoArgumentConstructor.Provider2' must have a public no-argument constructor",
                        file,
                        14L));
    }

    @Test
    public void testStaticProviderMethod() {
        JavaFileObject file = forResource("provider/StaticProviderMethod.java");
        Compilation compilation = compile(file);

        // Provider() methods are now valid (they're detected but not fully supported for classpath workaround)
        // However, these classes also have valid private constructors, so they should succeed
        assertThat(compilation).has(succeeded());
    }

    @Test
    public void testStaticNoProviderMethod() {
        JavaFileObject file = forResource("provider/StaticNoProviderMethod.java");
        Compilation compilation = compile(file);

        assertThat(compilation).has(failed());

        // Now explicitly rejects non-standard static methods
        assertThat(compilation)
                .extracting(Compilation::errors, DIAGNOSTICS)
                .hasSize(1)
                .extracting(Compilations::getDefaultMessage, Diagnostic::getSource, Diagnostic::getLineNumber)
                .containsOnly(tuple("Static method support not implemented yet", file, 15L));
    }

    @Test
    public void testStaticMultiProviderMethod() {
        JavaFileObject file = forResource("provider/StaticMultiProviderMethod.java");
        Compilation compilation = compile(file);

        // Provider() methods are now valid (they're detected but not fully supported for classpath workaround)
        // However, these classes also have valid private constructors, so they should succeed
        assertThat(compilation).has(failed());

        assertThat(compilation)
                .extracting(Compilation::errors, DIAGNOSTICS)
                .hasSize(2)
                .extracting(Compilations::getDefaultMessage, Diagnostic::getSource, Diagnostic::getLineNumber)
                .containsOnly(
                        tuple("Static method support not implemented yet", file, 15L),
                        tuple("Static method support not implemented yet", file, 19L));
    }

    @Test
    public void testDuplicatedAnnotation() {
        JavaFileObject file = forResource("provider/DuplicatedAnnotation.java");
        Compilation compilation = compile(file);

        assertThat(compilation).has(failed());

        assertThat(compilation)
                .extracting(Compilation::errors, DIAGNOSTICS)
                .hasSize(1)
                .extracting(Compilations::getDefaultMessage, Diagnostic::getSource, Diagnostic::getLineNumber)
                .containsOnly(tuple("Duplicated provider: 'DuplicatedAnnotation.Provider1'", file, 11L));
    }

    @Test
    public void testWithGenerics() {
        JavaFileObject file = forResource("provider/WithGenerics.java");
        Compilation compilation = compile(file);

        assertThat(compilation).has(succeeded());

        assertThat(compilation)
                .extracting(Compilation::generatedFiles, JAVA_FILE_OBJECTS)
                .filteredOn(fileNamed("/CLASS_OUTPUT/META-INF/services/WithGenerics$HelloService"))
                .singleElement()
                .extracting(Compilations::contentsAsUtf8StringList, LIST)
                .containsExactlyInAnyOrder("WithGenerics$Provider1", "WithGenerics$Provider2");
    }

    @Test
    public void testInferredService() {
        JavaFileObject file = forResource("provider/InferredService.java");
        Compilation compilation = compile(file);

        assertThat(compilation).has(succeeded());

        assertThat(compilation)
                .extracting(Compilation::generatedFiles, JAVA_FILE_OBJECTS)
                .filteredOn(fileNamed("/CLASS_OUTPUT/META-INF/services/InferredService$HelloService"))
                .singleElement()
                .extracting(Compilations::contentsAsUtf8StringList, LIST)
                .containsExactly("InferredService$Provider1");
    }

    @Test
    public void testVoidService() {
        JavaFileObject file = forResource("provider/VoidService.java");
        Compilation compilation = compile(file);

        assertThat(compilation).has(failed());

        assertThat(compilation)
                .extracting(Compilation::errors, DIAGNOSTICS)
                .hasSize(1)
                .extracting(Compilations::getDefaultMessage, Diagnostic::getSource, Diagnostic::getLineNumber)
                .containsOnly(tuple("Cannot infer service from provider ", file, 11L));
    }

    @Test
    @DisabledOnJre(JRE.JAVA_8)
    @Disabled("https://github.com/google/compile-testing/issues/335#issuecomment-1269011171")
    public void testModuleInfoWithoutAnnotation() {
        Compilation compilation = compile(
                forResource("provider/WithoutAnnotation.java"),
                forSourceLines(
                        "module-info",
                        "module xxx {",
                        "  exports provider;",
                        "  provides provider.WithoutAnnotation.HelloService with provider.WithoutAnnotation.Provider1;",
                        "}"));

        assertThat(compilation).has(succeededWithoutWarnings());
    }

    @Test
    @DisabledOnJre(JRE.JAVA_8)
    //    @Disabled("https://github.com/google/compile-testing/issues/335#issuecomment-1269011171")
    public void testModuleInfoWithAnnotation() {
        CompileTestBuilder.compilationTest()
                .addSources(
                        forResource(fixPackageNotVisible()),
                        forResource("provider/WithAnnotation.java"),
                        forSourceLines(
                                "module-info",
                                "module xxx {",
                                "  exports provider;",
                                "  provides provider.WithAnnotation.HelloService with provider.WithAnnotation.Provider1;",
                                "}"))
                .addProcessors(ServiceProviderProcessor.class)
                .compilationShouldSucceed()
                .expectThatFileObjectExists(
                        CLASS_OUTPUT,
                        "",
                        "META-INF/services/provider.WithAnnotation$HelloService",
                        CompileTestBuilderApi.ExpectedFileObjectMatcherKind.TEXT_IGNORE_LINE_ENDINGS,
                        readFromString("provider.WithAnnotation$Provider1\nprovider.WithAnnotation$Provider2"))
                .executeTest();
    }

    @Test
    public void testClassPathOrder() {
        JavaFileObject file = forResource("provider/ClassPathOrder.java");
        Compilation compilation = compile(file);

        assertThat(compilation).has(succeeded());

        assertThat(compilation)
                .extracting(Compilation::generatedFiles, JAVA_FILE_OBJECTS)
                .filteredOn(fileNamed("/CLASS_OUTPUT/META-INF/services/ClassPathOrder$HelloService"))
                .singleElement()
                .extracting(Compilations::contentsAsUtf8StringList, LIST)
                .containsExactly("ClassPathOrder$A", "ClassPathOrder$B", "ClassPathOrder$C");
    }

    @Test
    public void testEnumBatchProvider() {
        JavaFileObject file = forResource("provider/EnumBatchProvider.java");
        Compilation compilation = compile(file);

        assertThat(compilation).has(succeeded());

        // Check that the batch provider class was generated
        assertThat(compilation)
                .extracting(Compilation::generatedSourceFiles, JAVA_FILE_OBJECTS)
                .filteredOn(fileNamed("/SOURCE_OUTPUT/provider/PrimaryColorBatchProvider.java"))
                .hasSize(1);

        // Check that the enum is NOT registered in the Color service (only the batch provider should be)
        assertThat(compilation)
                .extracting(Compilation::generatedFiles, JAVA_FILE_OBJECTS)
                .filteredOn(fileNamed("/CLASS_OUTPUT/META-INF/services/provider.EnumBatchProvider$Color"))
                .isEmpty();

        // Check that the generated batch provider is registered in the ColorBatch service
        assertThat(compilation)
                .extracting(Compilation::generatedFiles, JAVA_FILE_OBJECTS)
                .filteredOn(fileNamed("/CLASS_OUTPUT/META-INF/services/provider.EnumBatchProvider$ColorBatch"))
                .singleElement()
                .extracting(Compilations::contentsAsUtf8StringList, LIST)
                .containsExactly("provider.PrimaryColorBatchProvider");
    }

    @Test
    public void testBatchProvidersShareServiceFile() {
        JavaFileObject file = forSourceLines(
                "provider.MultipleEnumBatchProviders",
                "package provider;",
                "import nbbrd.service.Quantifier;",
                "import nbbrd.service.ServiceDefinition;",
                "import nbbrd.service.ServiceProvider;",
                "import java.util.stream.Stream;",
                "public class MultipleEnumBatchProviders {",
                "    @ServiceDefinition(quantifier = Quantifier.MULTIPLE, batchType = ColorBatch.class)",
                "    public interface Color {",
                "        String getName();",
                "    }",
                "    public interface ColorBatch {",
                "        Stream<Color> getColors();",
                "    }",
                "    @ServiceProvider",
                "    public static class RegularColorBatch implements ColorBatch {",
                "        @Override",
                "        public Stream<Color> getColors() {",
                "            return Stream.empty();",
                "        }",
                "    }",
                "    @ServiceProvider",
                "    public enum PrimaryColor implements Color {",
                "        RED;",
                "        public String getName() { return name(); }",
                "    }",
                "    @ServiceProvider",
                "    public enum SecondaryColor implements Color {",
                "        BLUE;",
                "        public String getName() { return name(); }",
                "    }",
                "}");

        Compilation compilation = compile(file);

        assertThat(compilation).has(succeeded());
        assertThat(compilation)
                .extracting(Compilation::generatedFiles, JAVA_FILE_OBJECTS)
                .filteredOn(fileNamed("/CLASS_OUTPUT/META-INF/services/provider.MultipleEnumBatchProviders$ColorBatch"))
                .singleElement()
                .extracting(Compilations::contentsAsUtf8StringList, LIST)
                .containsExactlyInAnyOrder(
                        "provider.MultipleEnumBatchProviders$RegularColorBatch",
                        "provider.PrimaryColorBatchProvider",
                        "provider.SecondaryColorBatchProvider");
    }

    @Test
    public void testAbstractBatchClass() {
        JavaFileObject file = forSourceLines(
                "provider.AbstractBatchProvider",
                "package provider;",
                "import nbbrd.service.Quantifier;",
                "import nbbrd.service.ServiceDefinition;",
                "import nbbrd.service.ServiceProvider;",
                "import java.util.List;",
                "public class AbstractBatchProvider {",
                "    @ServiceDefinition(quantifier = Quantifier.MULTIPLE, batchType = Batch.class)",
                "    public interface Service {",
                "    }",
                "    public abstract static class Batch {",
                "        public abstract List<Service> getServices();",
                "    }",
                "    @ServiceProvider",
                "    public enum Provider implements Service {",
                "        A",
                "    }",
                "}");

        Compilation compilation = compile(file);

        assertThat(compilation).has(succeeded());
        assertThat(compilation)
                .extracting(Compilation::generatedSourceFiles, JAVA_FILE_OBJECTS)
                .filteredOn(fileNamed("/SOURCE_OUTPUT/provider/ProviderBatchProvider.java"))
                .singleElement()
                .extracting(Compilations::contentsAsUtf8String, STRING)
                .contains("extends AbstractBatchProvider.Batch");
    }

    @Test
    public void testIteratorBatchProvider() {
        JavaFileObject file = forSourceLines(
                "provider.IteratorBatchProvider",
                "package provider;",
                "import nbbrd.service.Quantifier;",
                "import nbbrd.service.ServiceDefinition;",
                "import nbbrd.service.ServiceProvider;",
                "import java.util.Iterator;",
                "public class IteratorBatchProvider {",
                "    @ServiceDefinition(quantifier = Quantifier.MULTIPLE, batchType = Batch.class)",
                "    public interface Service {",
                "    }",
                "    public interface Batch {",
                "        Iterator<Service> getServices();",
                "    }",
                "    @ServiceProvider",
                "    public enum Provider implements Service {",
                "        A,",
                "    }",
                "}");

        Compilation compilation = compile(file);

        assertThat(compilation).has(succeeded());
        assertThat(compilation)
                .extracting(Compilation::generatedSourceFiles, JAVA_FILE_OBJECTS)
                .filteredOn(fileNamed("/SOURCE_OUTPUT/provider/ProviderBatchProvider.java"))
                .singleElement()
                .extracting(Compilations::contentsAsUtf8String, STRING)
                .contains(".iterator()");
    }

    @Test
    public void testClassServiceDelegate() {
        JavaFileObject file = forSourceLines(
                "provider.ClassServiceDelegate",
                "package provider;",
                "import nbbrd.service.ServiceProvider;",
                "public class ClassServiceDelegate {",
                "    public abstract static class Service {",
                "        public abstract String getName();",
                "    }",
                "    public static class Impl extends Service {",
                "        @Override",
                "        public String getName() {",
                "            return \"name\";",
                "        }",
                "    }",
                "    @ServiceProvider(Service.class)",
                "    public static final Service INSTANCE = new Impl();",
                "}");

        Compilation compilation = compile(file);

        assertThat(compilation).has(succeeded());
        assertThat(compilation)
                .extracting(Compilation::generatedSourceFiles, JAVA_FILE_OBJECTS)
                .filteredOn(f -> f.getName().contains("ClassServiceDelegate_INSTANCEDelegate.java"))
                .singleElement()
                .extracting(Compilations::contentsAsUtf8String, STRING)
                .contains("extends ClassServiceDelegate.Service");
    }

    private URL fixPackageNotVisible() {
        try {
            return Paths.get(System.getProperty("user.dir"))
                    .getParent()
                    .resolve("java-service-annotation")
                    .resolve("src")
                    .resolve("main")
                    .resolve("java")
                    .resolve("nbbrd")
                    .resolve("service")
                    .resolve("ServiceProvider.java")
                    .toUri()
                    .toURL();
        } catch (MalformedURLException ex) {
            throw new RuntimeException(ex);
        }
    }

    @Test
    public void testStaticFieldDelegate() {
        JavaFileObject file = forResource("provider/StaticFieldDelegate.java");
        Compilation compilation = compile(file);

        assertThat(compilation).has(succeeded());

        // Check that the delegate wrapper class was generated
        assertThat(compilation)
                .extracting(Compilation::generatedSourceFiles, JAVA_FILE_OBJECTS)
                .filteredOn(f -> f.getName().contains("StaticFieldDelegate_INSTANCEDelegate.java"))
                .hasSize(1);

        // Check that the generated delegate is registered in the service
        assertThat(compilation)
                .extracting(Compilation::generatedFiles, JAVA_FILE_OBJECTS)
                .filteredOn(fileNamed("/CLASS_OUTPUT/META-INF/services/provider.StaticFieldDelegate$HelloService"))
                .singleElement()
                .extracting(Compilations::contentsAsUtf8StringList, LIST)
                .containsExactly("provider.StaticFieldDelegate_INSTANCEDelegate");
    }

    @Test
    public void testStaticMethodDelegate() {
        JavaFileObject file = forResource("provider/StaticMethodDelegate.java");
        Compilation compilation = compile(file);

        assertThat(compilation).has(succeeded());

        // Check that the delegate wrapper class was generated
        assertThat(compilation)
                .extracting(Compilation::generatedSourceFiles, JAVA_FILE_OBJECTS)
                .filteredOn(f -> f.getName().contains("StaticMethodDelegate_getInstanceDelegate.java"))
                .hasSize(1);

        // Check that the generated delegate is registered in the service
        assertThat(compilation)
                .extracting(Compilation::generatedFiles, JAVA_FILE_OBJECTS)
                .filteredOn(fileNamed("/CLASS_OUTPUT/META-INF/services/provider.StaticMethodDelegate$HelloService"))
                .singleElement()
                .extracting(Compilations::contentsAsUtf8StringList, LIST)
                .containsExactly("provider.StaticMethodDelegate_getInstanceDelegate");
    }

    @Test
    public void testEnumWithoutBatch() {
        JavaFileObject file = forResource("provider/EnumWithoutBatch.java");
        Compilation compilation = compile(file);

        assertThat(compilation).has(succeeded());

        // Check that delegate wrappers were generated for each enum constant
        assertThat(compilation)
                .extracting(Compilation::generatedSourceFiles, JAVA_FILE_OBJECTS)
                .filteredOn(f ->
                        f.getName().contains("PrimaryColor_") && f.getName().contains("Delegate.java"))
                .hasSize(3); // RED, BLUE, YELLOW

        // Check that the delegates are registered in the Color service
        assertThat(compilation)
                .extracting(Compilation::generatedFiles, JAVA_FILE_OBJECTS)
                .filteredOn(fileNamed("/CLASS_OUTPUT/META-INF/services/provider.EnumWithoutBatch$Color"))
                .singleElement()
                .extracting(Compilations::contentsAsUtf8StringList, LIST)
                .containsExactlyInAnyOrder(
                        "provider.PrimaryColor_REDDelegate",
                        "provider.PrimaryColor_BLUEDelegate",
                        "provider.PrimaryColor_YELLOWDelegate");
    }

    private Compilation compile(JavaFileObject... files) {
        return Compiler.javac().withProcessors(new ServiceProviderProcessor()).compile(files);
    }
}
