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
package internal.nbbrd.service.definition;

import static java.util.stream.Collectors.*;

import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.JavaFile;
import com.squareup.javapoet.TypeSpec;
import internal.nbbrd.service.ProcessorUtil;
import internal.nbbrd.service.Unreachable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.Processor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.tools.Diagnostic;

/**
 * @author Philippe Charles
 */
@org.openide.util.lookup.ServiceProvider(service = Processor.class)
@SupportedAnnotationTypes({
    "nbbrd.service.ServiceDefinition",
    "nbbrd.service.ServiceFilter",
    "nbbrd.service.ServiceSorter",
    "nbbrd.service.ServiceId"
})
public final class ServiceDefinitionProcessor extends AbstractProcessor {

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        //        if (roundEnv.processingOver()) {
        //            return false;
        //        }
        ServiceDefinitionCollector collector = new ServiceDefinitionCollector(processingEnv);
        ServiceDefinitionChecker checker = new ServiceDefinitionChecker(processingEnv);

        LoadData data = collector.collect(annotations, roundEnv);

        if (!data.getDefinitions().isEmpty()) {
            checker.checkModuleInfo(data.getDefinitions());
        }

        Map<ClassName, List<LoadDefinition>> definitionsByTopLevel = data.getDefinitions().stream()
                .filter(checker::checkDefinition)
                .collect(groupingBy(definition -> definition.getServiceType().topLevelClassName()));

        Map<ClassName, List<LoadFilter>> filtersByService = data.getFilters().stream()
                .filter(checker::checkFilter)
                .collect(groupingBy(
                        filter -> filter.getServiceType().map(ClassName::get).orElseThrow(Unreachable::new)));

        Map<ClassName, List<LoadSorter>> sortersByService = data.getSorters().stream()
                .filter(checker::checkSorter)
                .collect(groupingBy(
                        sorter -> sorter.getServiceType().map(ClassName::get).orElseThrow(Unreachable::new)));

        Map<ClassName, List<LoadId>> idsByService = data.getIds().stream()
                .filter(checker::checkId)
                .collect(groupingBy(
                        sorter -> sorter.getServiceType().map(ClassName::get).orElseThrow(Unreachable::new)));

        checker.checkIds(idsByService);

        definitionsByTopLevel
                .values()
                .forEach(definitions -> generate(ServiceDefinitionGenerator.allOf(
                        definitions, filtersByService, sortersByService, idsByService)));

        return true;
    }

    private void generate(List<ServiceDefinitionGenerator> generators) {
        Map<ClassName, List<ServiceDefinitionGenerator>> loaders = new LinkedHashMap<>();
        for (ServiceDefinitionGenerator generator : generators) {
            ClassName loaderName = generator.getDefinition().resolveLoaderName();
            List<String> names = loaderName.simpleNames();
            ClassName current = loaderName.topLevelClassName();
            for (int i = 0; i < names.size(); i++) {
                if (i > 0) {
                    current = current.nestedClass(names.get(i));
                }
                loaders.computeIfAbsent(current, key -> new ArrayList<>());
            }
            loaders.get(loaderName).add(generator);
        }

        loaders.keySet().stream()
                .filter(name -> name.equals(name.topLevelClassName()))
                .forEach(root -> writeFile(root.packageName(), generateLoader(root, loaders)));
    }

    private TypeSpec generateLoader(ClassName loaderName, Map<ClassName, List<ServiceDefinitionGenerator>> loaders) {
        List<ServiceDefinitionGenerator> generators = loaders.get(loaderName);
        boolean nested = !loaderName.equals(loaderName.topLevelClassName());
        TypeSpec.Builder result;
        if (generators == null || generators.isEmpty()) {
            result = TypeSpec.classBuilder(loaderName.simpleName()).addModifiers(Modifier.PUBLIC, Modifier.FINAL);
            if (nested) {
                result.addModifiers(Modifier.STATIC);
            }
        } else {
            if (generators.size() > 1) {
                processingEnv
                        .getMessager()
                        .printMessage(
                                Diagnostic.Kind.ERROR, "Multiple service definitions use loader name " + loaderName);
            }
            result = generators.get(0).generateLoader(nested).toBuilder();
        }
        loaders.keySet().stream()
                .filter(candidate -> isDirectChild(candidate, loaderName))
                .forEach(candidate -> result.addType(generateLoader(candidate, loaders)));
        return result.build();
    }

    private boolean isDirectChild(ClassName candidate, ClassName parent) {
        if (!candidate.topLevelClassName().equals(parent.topLevelClassName())) {
            return false;
        }
        List<String> candidateNames = candidate.simpleNames();
        List<String> parentNames = parent.simpleNames();
        return candidateNames.size() == parentNames.size() + 1
                && candidateNames.subList(0, parentNames.size()).equals(parentNames);
    }

    private void writeFile(String loaderPackage, TypeSpec loaderClass) {
        ProcessorUtil.write(
                processingEnv, JavaFile.builder(loaderPackage, loaderClass).build());
    }
}
