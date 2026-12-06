package io.github.subham1920.battlebox1920;

import io.papermc.paper.plugin.loader.PluginClasspathBuilder;
import io.papermc.paper.plugin.loader.PluginLoader;
import io.papermc.paper.plugin.loader.library.impl.MavenLibraryResolver;
import org.eclipse.aether.repository.RemoteRepository;
import org.jetbrains.annotations.NotNull;

/**
 * Modern Paper {@link PluginLoader} responsible for resolving runtime dependencies
 * from Maven Central without bloating the shaded plugin JAR.
 *
 * <p>Runtime libraries such as HikariCP and JDBC drivers (SQLite, MySQL, MariaDB,
 * PostgreSQL) will be registered here as storage modules are implemented.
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

        // Future runtime dependencies (e.g. HikariCP, SQLite/MySQL/MariaDB/PostgreSQL drivers)
        // will be added via resolver.addDependency(new Dependency(new DefaultArtifact(...), null))

        classpathBuilder.addLibrary(resolver);
    }
}
