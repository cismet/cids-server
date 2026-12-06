/***************************************************
*
* cismet GmbH, Saarbruecken, Germany
*
*              ... and it just works.
*
****************************************************/
package de.cismet.cids.utils;

import com.sun.jersey.api.client.Client;

import org.junit.Test;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.*;

/**
 * Tests, that requests with the same path can use separate pools, so that slow requests, e.g. of a specific server
 * action, cannot block all connections of the path.
 *
 * @author   therter
 * @version  $Revision$, $Date$
 */
public class JerseyClientCachePoolKeyTest {

    //~ Static fields/initializers ---------------------------------------------

    private static final String PATH = "executeTask";
    private static final String TUNNEL_POOL_KEY = "executeTask/httpTunnelAction";
    private static final int PATH_POOL_SIZE = 2;
    private static final int TUNNEL_POOL_SIZE = 1;

    //~ Methods ----------------------------------------------------------------

    /**
     * A configured pool key must use its own clients.
     */
    @Test
    public void testConfiguredPoolKeyUsesSeparatePool() {
        final JerseyClientCache cache = createCache("http://localhost:1/configured/");
        final Set<Client> pathClients = getClients(cache, PATH);
        final Set<Client> tunnelClients = getClients(cache, PATH, TUNNEL_POOL_KEY);

        assertEquals(PATH_POOL_SIZE, pathClients.size());
        assertEquals(TUNNEL_POOL_SIZE, tunnelClients.size());

        for (final Client client : tunnelClients) {
            assertFalse(pathClients.contains(client));
        }
    }

    /**
     * A pool key without configuration must use the pool of the path.
     */
    @Test
    public void testUnconfiguredPoolKeyUsesPoolOfPath() {
        final JerseyClientCache cache = createCache("http://localhost:1/unconfigured/");
        final Set<Client> pathClients = getClients(cache, PATH);
        final Set<Client> otherClients = getClients(cache, PATH, "executeTask/otherAction");

        assertEquals(pathClients, otherClients);
    }

    /**
     * If only a less specific pool key is configured, a separate pool for the most specific key must be created with
     * the settings of the configured pool. Recreating the pools must keep these settings.
     */
    @Test
    public void testPoolIsDerivedFromLessSpecificPoolKey() {
        final JerseyClientCache cache = createCache("http://localhost:1/derived/");
        final Set<Client> tunnelClients = getClients(cache, PATH, TUNNEL_POOL_KEY);
        final Set<Client> hostAClients = getClients(cache, PATH, TUNNEL_POOL_KEY + "/a.example.org", TUNNEL_POOL_KEY);
        final Set<Client> hostBClients = getClients(cache, PATH, TUNNEL_POOL_KEY + "/b.example.org", TUNNEL_POOL_KEY);

        assertEquals(TUNNEL_POOL_SIZE, hostAClients.size());
        assertEquals(TUNNEL_POOL_SIZE, hostBClients.size());
        assertTrue(Collections.disjoint(hostAClients, tunnelClients));
        assertTrue(Collections.disjoint(hostAClients, hostBClients));
        assertTrue(Collections.disjoint(hostAClients, getClients(cache, PATH)));

        // the derived pool will be reused
        assertEquals(hostAClients, getClients(cache, PATH, TUNNEL_POOL_KEY + "/a.example.org", TUNNEL_POOL_KEY));

        cache.recreatePool();

        assertEquals(
            TUNNEL_POOL_SIZE,
            getClients(cache, PATH, TUNNEL_POOL_KEY + "/a.example.org", TUNNEL_POOL_KEY).size());
    }

    /**
     * Recreating the pools must keep the configured pool sizes.
     */
    @Test
    public void testRecreatePoolKeepsConfiguredPoolSizes() {
        final JerseyClientCache cache = createCache("http://localhost:1/recreate/");
        final Set<Client> oldTunnelClients = getClients(cache, PATH, TUNNEL_POOL_KEY);

        cache.recreatePool();

        final Set<Client> tunnelClients = getClients(cache, PATH, TUNNEL_POOL_KEY);

        assertEquals(PATH_POOL_SIZE, getClients(cache, PATH).size());
        assertEquals(TUNNEL_POOL_SIZE, tunnelClients.size());
        assertNotEquals(oldTunnelClients, tunnelClients);
    }

    /**
     * Creates a cache with a configured pool for the path and a separate pool for the tunnel action.
     *
     * @param   resource  the root resource of the cache. Every test should use its own resource, because the
     *                    instances are cached
     *
     * @return  DOCUMENT ME!
     */
    private static JerseyClientCache createCache(final String resource) {
        final RestHttpClientConfiguration.PathConfiguration pathConfig =
            new RestHttpClientConfiguration.PathConfiguration();
        pathConfig.setPath(PATH);
        pathConfig.setPoolSize(PATH_POOL_SIZE);

        final RestHttpClientConfiguration.PathConfiguration tunnelConfig =
            new RestHttpClientConfiguration.PathConfiguration();
        tunnelConfig.setPath(TUNNEL_POOL_KEY);
        tunnelConfig.setPoolSize(TUNNEL_POOL_SIZE);

        final RestHttpClientConfiguration configuration = new RestHttpClientConfiguration();
        configuration.setConfig(new RestHttpClientConfiguration.PathConfiguration[] { pathConfig, tunnelConfig });

        final JerseyClientCache cache = JerseyClientCache.getInstance(resource, null);
        cache.applyConfiguration(configuration);

        return cache;
    }

    /**
     * Collects the distinct clients, which are provided for the given path and pool key. The pools provide their
     * clients round robin, so more requests than the largest pool size return all clients of a pool.
     *
     * @param   cache    DOCUMENT ME!
     * @param   path     DOCUMENT ME!
     * @param   poolKeys  DOCUMENT ME!
     *
     * @return  DOCUMENT ME!
     */
    private static Set<Client> getClients(final JerseyClientCache cache,
            final String path,
            final String... poolKeys) {
        final Set<Client> clients = new HashSet<>();

        for (int i = 0; i < (PATH_POOL_SIZE * 2); ++i) {
            clients.add(cache.getJerseyHttpClient(path, poolKeys));
        }

        return clients;
    }
}
