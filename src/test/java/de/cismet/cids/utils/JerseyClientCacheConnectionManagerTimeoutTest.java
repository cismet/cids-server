/***************************************************
*
* cismet GmbH, Saarbruecken, Germany
*
*              ... and it just works.
*
****************************************************/
package de.cismet.cids.utils;

import com.sun.jersey.api.client.Client;

import org.apache.commons.httpclient.ConnectionPoolTimeoutException;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.rmi.RemoteException;

import de.cismet.cids.server.ws.rest.RESTfulSerialInterfaceConnector;

import de.cismet.connectioncontext.ConnectionContext;

import static org.junit.Assert.*;

/**
 * Tests, that a request fails, if it does not get a free connection of the pool within the connection manager
 * timeout, and that such a request is not retried with a recreated pool, because this would bypass the limit of the
 * pool.
 *
 * @author   therter
 * @version  $Revision$, $Date$
 */
public class JerseyClientCacheConnectionManagerTimeoutTest {

    //~ Static fields/initializers ---------------------------------------------

    private static final String TUNNEL_POOL_KEY = "executeTask/httpTunnelAction";
    private static final int CONNECTION_MANAGER_TIMEOUT = 500;
    private static final int READ_TIMEOUT = 10000;
    // one client has 2 connections per host
    private static final int MAX_CONNECTIONS = 2;
    private static final int MAX_FAILURE_DURATION = 5000;
    private static final int TEST_TIMEOUT = 30000;

    //~ Instance fields --------------------------------------------------------

    private SilentHttpServer server;

    //~ Methods ----------------------------------------------------------------

    /**
     * DOCUMENT ME!
     *
     * @throws  Exception  DOCUMENT ME!
     */
    @Before
    public void setUp() throws Exception {
        server = new SilentHttpServer();
    }

    /**
     * DOCUMENT ME!
     */
    @After
    public void tearDown() {
        if (server != null) {
            server.stop();
        }
    }

    /**
     * A request, which does not get a free connection, must fail after the connection manager timeout.
     *
     * @throws  Exception  DOCUMENT ME!
     */
    @Test(timeout = TEST_TIMEOUT)
    public void testRequestFailsWithoutFreeConnection() throws Exception {
        final JerseyClientCache cache = createCache(server.getBaseUrl());
        final Client client = cache.getJerseyHttpClient("executeTask", TUNNEL_POOL_KEY);

        for (int i = 0; i < MAX_CONNECTIONS; ++i) {
            startInBackground(new Runnable() {

                    @Override
                    public void run() {
                        client.resource(server.getBaseUrl() + "executeTask").get(String.class);
                    }
                });
        }

        server.waitForConnections(MAX_CONNECTIONS);

        final long start = System.currentTimeMillis();

        try {
            client.resource(server.getBaseUrl() + "executeTask").get(String.class);
            fail("the request should fail, because there is no free connection");
        } catch (final Exception ex) {
            assertTrue("unexpected exception: " + ex, isCausedBy(ex, ConnectionPoolTimeoutException.class));
        }

        final long duration = System.currentTimeMillis() - start;

        assertTrue("the request failed after " + duration + " ms", duration < MAX_FAILURE_DURATION);
        assertEquals(MAX_CONNECTIONS, server.getConnectionCount());
    }

    /**
     * The connector must not recreate the pool and retry the request, if there is no free connection. Otherwise, the
     * retried request would use a new connection and wait for the read timeout.
     *
     * @throws  Exception  DOCUMENT ME!
     */
    @Test(timeout = TEST_TIMEOUT)
    public void testConnectorDoesNotRetryWithoutFreeConnection() throws Exception {
        final JerseyClientCache cache = createCache(server.getBaseUrl());
        final RESTfulSerialInterfaceConnector connector = new RESTfulSerialInterfaceConnector(server.getBaseUrl());
        final Client tunnelClient = cache.getJerseyHttpClient("executeTask", TUNNEL_POOL_KEY);

        for (int i = 0; i < MAX_CONNECTIONS; ++i) {
            startInBackground(new Runnable() {

                    @Override
                    public void run() {
                        executeTunnelAction(connector);
                    }
                });
        }

        server.waitForConnections(MAX_CONNECTIONS);

        final long start = System.currentTimeMillis();

        try {
            executeTunnelActionWithException(connector);
            fail("the request should fail, because there is no free connection");
        } catch (final RemoteException ex) {
            assertTrue("unexpected exception: " + ex, isCausedBy(ex, ConnectionPoolTimeoutException.class));
        }

        final long duration = System.currentTimeMillis() - start;

        assertTrue("the request failed after " + duration + " ms", duration < MAX_FAILURE_DURATION);
        assertEquals(MAX_CONNECTIONS, server.getConnectionCount());
        // the pool was not recreated
        assertSame(tunnelClient, cache.getJerseyHttpClient("executeTask", TUNNEL_POOL_KEY));
    }

    /**
     * Creates a cache with a separate pool for the tunnel action, which has one client and a connection manager
     * timeout.
     *
     * @param   resource  the root resource of the cache. Every test should use its own resource, because the
     *                    instances are cached
     *
     * @return  DOCUMENT ME!
     */
    private static JerseyClientCache createCache(final String resource) {
        final RestHttpClientConfiguration.PathConfiguration tunnelConfig =
            new RestHttpClientConfiguration.PathConfiguration();
        tunnelConfig.setPath(TUNNEL_POOL_KEY);
        tunnelConfig.setPoolSize(1);
        tunnelConfig.setReadTimeout(READ_TIMEOUT);
        tunnelConfig.setConnectionManagerTimeout(CONNECTION_MANAGER_TIMEOUT);

        final RestHttpClientConfiguration configuration = new RestHttpClientConfiguration();
        configuration.setConfig(new RestHttpClientConfiguration.PathConfiguration[] { tunnelConfig });

        final JerseyClientCache cache = JerseyClientCache.getInstance(resource, null);
        cache.applyConfiguration(configuration);

        return cache;
    }

    /**
     * DOCUMENT ME!
     *
     * @param  connector  DOCUMENT ME!
     */
    private static void executeTunnelAction(final RESTfulSerialInterfaceConnector connector) {
        try {
            executeTunnelActionWithException(connector);
        } catch (final RemoteException ex) {
            // the server never responds
        }
    }

    /**
     * DOCUMENT ME!
     *
     * @param   connector  DOCUMENT ME!
     *
     * @throws  RemoteException  DOCUMENT ME!
     */
    private static void executeTunnelActionWithException(final RESTfulSerialInterfaceConnector connector)
            throws RemoteException {
        connector.executeTask(null, "httpTunnelAction", "test", null, ConnectionContext.createDeprecated());
    }

    /**
     * DOCUMENT ME!
     *
     * @param  runnable  DOCUMENT ME!
     */
    private static void startInBackground(final Runnable runnable) {
        final Thread t = new Thread(new Runnable() {

                    @Override
                    public void run() {
                        try {
                            runnable.run();
                        } catch (final Exception ex) {
                            // the server never responds
                        }
                    }
                });

        t.setDaemon(true);
        t.start();
    }

    /**
     * DOCUMENT ME!
     *
     * @param   exception  DOCUMENT ME!
     * @param   type       DOCUMENT ME!
     *
     * @return  DOCUMENT ME!
     */
    private static boolean isCausedBy(final Throwable exception, final Class<? extends Throwable> type) {
        Throwable cause = exception;

        while (cause != null) {
            if (type.isInstance(cause)) {
                return true;
            }

            cause = cause.getCause();
        }

        return false;
    }
}
