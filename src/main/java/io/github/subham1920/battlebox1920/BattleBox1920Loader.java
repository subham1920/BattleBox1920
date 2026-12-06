package io.github.subham1920.battlebox1920;

import io.papermc.paper.plugin.loader.PluginClasspathBuilder;
import io.papermc.paper.plugin.loader.PluginLoader;
import io.papermc.paper.plugin.loader.library.impl.MavenLibraryResolver;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.graph.Exclusion;
import org.eclipse.aether.repository.RemoteRepository;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Modern Paper {@link PluginLoader} responsible for resolving runtime dependencies
 * from Maven Central without bloating the shaded plugin JAR.
 */
@SuppressWarnings("UnstableApiUsage")
public final class BattleBox1920Loader implements PluginLoader {

    @Override
    public void classloader(@NotNull PluginClasspathBuilder classpathBuilder) {
        MavenLibraryResolver resolver = new MavenLibraryResolver();
        resolver.addRepository(new RemoteRepository.Builder(
                "central",
                "default",
                MavenLibraryResolver.MAVEN_CENTRAL_DEFAULT_MIRROR
        ).build());

        resolver.addDependency(new Dependency(new DefaultArtifact("com.zaxxer:HikariCP:7.1.0"), null));
        resolver.addDependency(new Dependency(new DefaultArtifact("org.xerial:sqlite-jdbc:3.54.1.0"), null));
        resolver.addDependency(new Dependency(
                new DefaultArtifact("com.mysql:mysql-connector-j:26.10.0"),
                null,
                false,
                List.of(new Exclusion("com.google.protobuf", "protobuf-java", "*", "*"))
        ));
        resolver.addDependency(new Dependency(new DefaultArtifact("org.mariadb.jdbc:mariadb-java-client:4.0.0"), null));
        resolver.addDependency(new Dependency(new DefaultArtifact("org.postgresql:postgresql:42.7.15"), null));

        classpathBuilder.addLibrary(resolver);
    }
}
