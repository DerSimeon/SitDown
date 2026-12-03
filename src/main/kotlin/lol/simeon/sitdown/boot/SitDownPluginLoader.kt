package lol.simeon.sitdown.boot

import io.papermc.paper.plugin.loader.PluginClasspathBuilder
import io.papermc.paper.plugin.loader.PluginLoader
import org.slf4j.LoggerFactory
import xyz.jpenilla.gremlin.runtime.DependencyCache
import xyz.jpenilla.gremlin.runtime.DependencyResolver
import xyz.jpenilla.gremlin.runtime.DependencySet
import xyz.jpenilla.gremlin.runtime.logging.Slf4jGremlinLogger
import xyz.jpenilla.gremlin.runtime.platformsupport.PaperClasspathAppender

@Suppress("UnstableApiUsage")
class SitDownPluginLoader : PluginLoader {
    override fun classloader(classpathBuilder: PluginClasspathBuilder) {
        val context = classpathBuilder.context
        context.logger.info("SitDown is resolving runtime dependencies...")
        val cacheDirectory = context.dataDirectory.parent.resolve("../libraries")
        val dependencySet = DependencySet.readDefault(javaClass.classLoader)
        val dependencyCache = DependencyCache(cacheDirectory)
        val resolver = DependencyResolver(
            Slf4jGremlinLogger(LoggerFactory.getLogger(SitDownPluginLoader::class.java.simpleName)),
        )
        try {
            val jarFiles = resolver.resolve(dependencySet, dependencyCache).jarFiles()
            PaperClasspathAppender(classpathBuilder).append(jarFiles)
        } catch (exception: Exception) {
            throw RuntimeException("Failed to resolve SitDown runtime dependencies", exception)
        } finally {
            resolver.close()
            dependencyCache.cleanup()
        }
        context.logger.info("Logical runtime dependencies resolved")
    }
}
