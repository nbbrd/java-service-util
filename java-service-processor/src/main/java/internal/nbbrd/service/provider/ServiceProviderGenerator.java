package internal.nbbrd.service.provider;

import static java.util.stream.Collectors.groupingBy;

import com.squareup.javapoet.*;
import internal.nbbrd.service.ProcessorTool;
import internal.nbbrd.service.ProcessorUtil;
import java.io.IOException;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.*;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.ElementFilter;
import javax.lang.model.util.Types;
import nbbrd.service.ServiceDefinition;

final class ServiceProviderGenerator extends ProcessorTool {

    public ServiceProviderGenerator(Supplier<ProcessingEnvironment> envSupplier) {
        super(envSupplier);
    }

    public void generate(List<ProviderRef> annotationRefs) throws IOException {
        // Generate batch providers for enums and collect their batch service registrations
        List<BatchProviderRef> batchRefs = collectBatchProviderRefs(annotationRefs);
        List<BatchProviderRegistration> batchRegistrations = generateBatchProviders(batchRefs);

        // Generate delegates for enum constants when batchType is not defined
        List<ProviderRef> enumDelegateRefs = generateEnumDelegates(annotationRefs, batchRefs);

        // Filter out enum providers that have batch providers or enum delegates generated
        Set<TypeElement> enumsWithBatchProviders =
                batchRefs.stream().map(BatchProviderRef::getEnumProvider).collect(Collectors.toSet());
        Set<TypeElement> enumsWithDelegates =
                enumDelegateRefs.stream().map(ProviderRef::getProvider).collect(Collectors.toSet());

        List<ProviderRef> refsToRegister = annotationRefs.stream()
                .filter(ref -> !enumsWithBatchProviders.contains(ref.getProvider()))
                .filter(ref -> !enumsWithDelegates.contains(ref.getProvider()))
                .collect(Collectors.toList());

        // Add enum delegate refs to the list to register
        refsToRegister.addAll(enumDelegateRefs);

        // Register in SPI files
        ClassPathRegistry classPath = new ClassPathRegistry(getEnv());
        Map<TypeElement, List<ProviderConfigurationFileLine>> linesByService = new LinkedHashMap<>();
        registerClassPath(refsToRegister, classPath, linesByService);
        registerBatchProviders(batchRegistrations, classPath, linesByService);
        for (Map.Entry<TypeElement, List<ProviderConfigurationFileLine>> entry : linesByService.entrySet()) {
            classPath.writeLinesByService(entry.getValue(), entry.getKey());
        }
    }

    private void registerClassPath(
            List<ProviderRef> annotationRefs,
            ClassPathRegistry classPath,
            Map<TypeElement, List<ProviderConfigurationFileLine>> linesByService)
            throws IOException {
        for (Map.Entry<TypeElement, List<ProviderRef>> x :
                getRefByService(annotationRefs).entrySet()) {
            registerClassPath(x.getKey(), x.getValue(), classPath, linesByService);
        }
    }

    private void registerClassPath(
            TypeElement service,
            List<ProviderRef> refs,
            ClassPathRegistry classPath,
            Map<TypeElement, List<ProviderConfigurationFileLine>> linesByService)
            throws IOException {
        List<ProviderRef> providerRefs = generateDelegates(refs);
        providerRefs.sort(BY_PROVIDER_NAME);

        addLines(service, classPath.formatAll(service, providerRefs), classPath, linesByService);
    }

    private void addLines(
            TypeElement service,
            List<ProviderConfigurationFileLine> newLines,
            ClassPathRegistry classPath,
            Map<TypeElement, List<ProviderConfigurationFileLine>> linesByService)
            throws IOException {
        if (!linesByService.containsKey(service)) {
            linesByService.put(service, new ArrayList<>(classPath.readLinesByService(service)));
        }
        List<ProviderConfigurationFileLine> lines = linesByService.get(service);
        newLines.stream().filter(line -> !lines.contains(line)).forEach(lines::add);
    }

    private List<ProviderRef> generateDelegates(List<ProviderRef> refs) {
        List<ProviderRef> result = new ArrayList<>();
        for (ProviderRef ref : refs) {
            if (ref.getDelegateSource().isPresent()) {
                // Generate delegate wrapper for static field/method
                Element source = ref.getDelegateSource().get();
                String generatedClassName = generateDelegateWrapper(ref, source);
                result.add(new ProviderRef(
                        ref.getService(), ref.getProvider(), Optional.empty(), Optional.of(generatedClassName)));
            } else {
                result.add(ref);
            }
        }
        return result;
    }

    private String generateDelegateWrapper(ProviderRef ref, Element source) {
        String delegateClassName = ref.getProvider().getSimpleName() + "_" + source.getSimpleName() + "Delegate";

        // Get all methods from the service type
        List<ExecutableElement> methods =
                ElementFilter.methodsIn(getEnv().getElementUtils().getAllMembers(ref.getService())).stream()
                        .filter(m -> !m.getEnclosingElement().equals(getEnv().asTypeElement(Object.class))
                                || m.getModifiers().contains(Modifier.PUBLIC))
                        .filter(m -> !m.getModifiers().contains(Modifier.FINAL))
                        .filter(m -> !m.getModifiers().contains(Modifier.NATIVE))
                        .filter(m -> !m.getModifiers().contains(Modifier.STATIC))
                        .collect(Collectors.toList());

        // Generate delegate wrapper with custom name and constructor
        TypeSpec delegateSpec =
                buildDelegateClass(ref.getService(), delegateClassName, methods, ref.getProvider(), source);

        // Write the file
        String packageName = getEnv().getElementUtils()
                .getPackageOf(ref.getProvider())
                .getQualifiedName()
                .toString();
        JavaFile javaFile = JavaFile.builder(packageName, delegateSpec).build();
        ProcessorUtil.write(getEnv(), javaFile);

        // Return the fully qualified class name
        return packageName.isEmpty() ? delegateClassName : packageName + "." + delegateClassName;
    }

    private TypeSpec buildDelegateClass(
            TypeElement service,
            String className,
            List<ExecutableElement> methods,
            TypeElement provider,
            Element source) {
        ClassName serviceType = ClassName.get(service);
        FieldSpec delegateField = FieldSpec.builder(serviceType, "delegate", Modifier.PRIVATE, Modifier.FINAL)
                .build();

        MethodSpec constructor = MethodSpec.constructorBuilder()
                .addModifiers(Modifier.PUBLIC)
                .addJavadoc("Creates a new delegate instance.\n")
                .addJavadoc(
                        "<p>The delegate wraps {@code $T.$L} which serves as the source for all method calls.</p>\n",
                        provider,
                        source.getSimpleName())
                .addStatement(
                        "this.$N = $T.$L$L",
                        delegateField,
                        provider,
                        source.getSimpleName(),
                        source.getKind() == ElementKind.METHOD ? "()" : "")
                .build();

        TypeSpec.Builder result = TypeSpec.classBuilder(className)
                .addModifiers(Modifier.PUBLIC, Modifier.FINAL)
                .addJavadoc("Generated delegate wrapper for {@link $T}.\n", serviceType)
                .addJavadoc(
                        "<p>This class delegates all method calls to {@code $T.$L}.</p>\n",
                        provider,
                        source.getSimpleName())
                .addJavadoc("<p>Generated by {@code @ServiceProvider} annotation processor.</p>\n")
                .addField(delegateField)
                .addMethod(constructor);

        addSupertype(result, service, serviceType);
        methods.forEach(method -> result.addMethod(buildDelegateMethod(method)));

        return result.build();
    }

    private void addSupertype(TypeSpec.Builder result, TypeElement type, ClassName typeName) {
        if (type.getKind() == ElementKind.INTERFACE) {
            result.addSuperinterface(typeName);
        } else {
            result.superclass(typeName);
        }
    }

    private MethodSpec buildDelegateMethod(ExecutableElement method) {
        MethodSpec.Builder builder = MethodSpec.overriding(method);

        String args = method.getParameters().stream()
                .map(p -> p.getSimpleName().toString())
                .collect(Collectors.joining(", "));

        if (method.getReturnType().getKind() == TypeKind.VOID) {
            builder.addStatement("delegate.$L($L)", method.getSimpleName(), args);
        } else {
            builder.addStatement("return delegate.$L($L)", method.getSimpleName(), args);
        }

        return builder.build();
    }

    private List<BatchProviderRef> collectBatchProviderRefs(List<ProviderRef> refs) {
        List<BatchProviderRef> result = new ArrayList<>();
        for (ProviderRef ref : refs) {
            if (ref.getProvider().getKind() == ElementKind.ENUM) {
                getBatchProviderRef(ref).ifPresent(result::add);
            }
        }
        return result;
    }

    private List<ProviderRef> generateEnumDelegates(
            List<ProviderRef> annotationRefs, List<BatchProviderRef> batchRefs) {
        // Get enum providers that have batch providers
        Set<TypeElement> enumsWithBatchProviders =
                batchRefs.stream().map(BatchProviderRef::getEnumProvider).collect(Collectors.toSet());

        List<ProviderRef> result = new ArrayList<>();

        for (ProviderRef ref : annotationRefs) {
            // Only process enums that don't have batch providers
            if (ref.getProvider().getKind() == ElementKind.ENUM
                    && !enumsWithBatchProviders.contains(ref.getProvider())) {

                // Get all enum constants
                List<VariableElement> enumConstants =
                        ElementFilter.fieldsIn(ref.getProvider().getEnclosedElements()).stream()
                                .filter(field -> field.getKind() == ElementKind.ENUM_CONSTANT)
                                .collect(Collectors.toList());

                // Generate a delegate for each enum constant
                for (VariableElement enumConstant : enumConstants) {
                    String generatedClassName = generateDelegateWrapper(ref, enumConstant);
                    result.add(new ProviderRef(
                            ref.getService(), ref.getProvider(), Optional.empty(), Optional.of(generatedClassName)));
                }
            }
        }

        return result;
    }

    private List<ProviderRef> filterOutEnumsWithBatchProviders(
            List<ProviderRef> annotationRefs, List<BatchProviderRef> batchRefs) {
        // Create a set of enum providers that have batch providers for quick lookup
        Set<TypeElement> enumsWithBatchProviders =
                batchRefs.stream().map(BatchProviderRef::getEnumProvider).collect(Collectors.toSet());

        // Filter out those enum providers
        return annotationRefs.stream()
                .filter(ref -> !enumsWithBatchProviders.contains(ref.getProvider()))
                .collect(Collectors.toList());
    }

    private Optional<BatchProviderRef> getBatchProviderRef(ProviderRef ref) {
        ServiceDefinition annotation = ref.getService().getAnnotation(ServiceDefinition.class);
        if (annotation == null) {
            return Optional.empty();
        }

        TypeMirror batchType = ProcessorUtil.extractResultType(annotation::batchType);
        if (batchType.toString().equals(Void.class.getName())) {
            return Optional.empty();
        }

        TypeElement batchTypeElement = getEnv().asTypeElement(batchType);
        return findBatchMethod(batchTypeElement, ref.getService())
                .map(method -> new BatchProviderRef(
                        batchTypeElement,
                        ref.getProvider(),
                        ref.getService(),
                        method.getSimpleName().toString(),
                        method.getReturnType()));
    }

    private Optional<ExecutableElement> findBatchMethod(TypeElement batchType, TypeElement serviceType) {
        Types types = getEnv().getTypeUtils();
        return ElementFilter.methodsIn(batchType.getEnclosedElements()).stream()
                .filter(method -> method.getModifiers().contains(Modifier.PUBLIC))
                .filter(method -> !method.getModifiers().contains(Modifier.STATIC))
                .filter(method -> method.getParameters().isEmpty())
                .filter(method -> isBatchReturnType(method.getReturnType(), serviceType, types))
                .findFirst();
    }

    private boolean isBatchReturnType(TypeMirror returnType, TypeElement serviceType, Types types) {
        return BatchMethodHelper.resolve(returnType, serviceType, types, getEnv().getElementUtils()) != null;
    }

    private List<BatchProviderRegistration> generateBatchProviders(List<BatchProviderRef> batchRefs) {
        List<BatchProviderRegistration> result = new ArrayList<>();
        for (BatchProviderRef ref : batchRefs) {
            String providerClassName = generateBatchProvider(ref);
            result.add(new BatchProviderRegistration(ref.getBatchType(), providerClassName));
        }
        return result;
    }

    private String generateBatchProvider(BatchProviderRef ref) {
        TypeSpec batchImpl = buildBatchClass(ref);
        String packageName = getEnv().getElementUtils()
                .getPackageOf(ref.getEnumProvider())
                .getQualifiedName()
                .toString();
        JavaFile javaFile = JavaFile.builder(packageName, batchImpl).build();
        ProcessorUtil.write(getEnv(), javaFile);

        // Return the fully qualified class name
        return packageName.isEmpty()
                ? ref.getEnumProvider().getSimpleName() + "BatchProvider"
                : packageName + "." + ref.getEnumProvider().getSimpleName() + "BatchProvider";
    }

    private void registerBatchProviders(
            List<BatchProviderRegistration> registrations,
            ClassPathRegistry classPath,
            Map<TypeElement, List<ProviderConfigurationFileLine>> linesByService)
            throws IOException {
        for (BatchProviderRegistration registration : registrations) {
            ProviderConfigurationFileLine line =
                    ProviderConfigurationFileLine.ofProviderBinaryName(registration.getProviderClassName());
            addLines(registration.getBatchService(), Collections.singletonList(line), classPath, linesByService);
        }
    }

    private TypeSpec buildBatchClass(BatchProviderRef ref) {
        String className = ref.getEnumProvider().getSimpleName() + "BatchProvider";
        ClassName enumName = ClassName.get(ref.getEnumProvider());
        ClassName batchName = ClassName.get(ref.getBatchType());

        MethodSpec method = MethodSpec.methodBuilder(ref.getBatchMethodName())
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(Override.class)
                .returns(TypeName.get(ref.getBatchMethodReturnType()))
                .addStatement("return $L", buildBatchMethodBody(enumName, ref))
                .build();

        TypeSpec.Builder result = TypeSpec.classBuilder(className).addModifiers(Modifier.PUBLIC, Modifier.FINAL);
        addSupertype(result, ref.getBatchType(), batchName);
        return result.addMethod(method).build();
    }

    private CodeBlock buildBatchMethodBody(ClassName enumName, BatchProviderRef ref) {
        BatchMethodHelper.ReturnKind kind = BatchMethodHelper.resolve(
                ref.getBatchMethodReturnType(), ref.getService(),
                getEnv().getTypeUtils(), getEnv().getElementUtils());

        if (kind == BatchMethodHelper.ReturnKind.STREAM) {
            return CodeBlock.of("$T.stream($T.values())", Arrays.class, enumName);
        } else if (kind == BatchMethodHelper.ReturnKind.ARRAY) {
            return CodeBlock.of("$T.values()", enumName);
        } else if (kind == BatchMethodHelper.ReturnKind.ITERATOR) {
            return CodeBlock.of(
                    "$T.<$T>asList($T.values()).iterator()", Arrays.class, ClassName.get(ref.getService()), enumName);
        } else {
            return CodeBlock.of("$T.asList($T.values())", Arrays.class, enumName);
        }
    }

    private static Map<TypeElement, List<ProviderRef>> getRefByService(List<ProviderRef> annotationRefs) {
        return annotationRefs.stream().collect(groupingBy(ProviderRef::getService));
    }

    static List<ProviderConfigurationFileLine> concat(
            List<ProviderConfigurationFileLine> first, List<ProviderConfigurationFileLine> second) {
        return Stream.concat(first.stream(), second.stream()).collect(Collectors.toList());
    }

    private static final Comparator<ProviderRef> BY_PROVIDER_NAME =
            Comparator.comparing(ref -> ref.getProvider().getQualifiedName().toString());
}
