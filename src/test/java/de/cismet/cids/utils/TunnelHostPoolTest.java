/***************************************************
*
* cismet GmbH, Saarbruecken, Germany
*
*              ... and it just works.
*
****************************************************/
package de.cismet.cids.utils;

import org.apache.commons.httpclient.ConnectionPoolTimeoutException;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.net.URL;

import java.rmi.RemoteException;

import de.cismet.cids.server.actions.HttpTunnelAction;
import de.cismet.cids.server.actions.ServerActionParameter;
import de.cismet.cids.server.ws.rest.RESTfulSerialInterfaceConnector;

import de.cismet.connectioncontext.ConnectionContext;

import static org.junit.Assert.*;

/**
 * Tests, that the requests of the HttpTunnelAction can use a separate pool for the host of their url, so that an
 * unreachable host cannot block the requests to other hosts.
 *
 * @author   therter
 * @version  $Revision$, $Date$
 */
public class TunnelHostPoolTest {

    //~ Static fields/initializers ---------------------------------------------

    private static final String TUNNEL_POOL_KEY = "executeTask/httpTunnelAction";
    private static final String SLOW_HOST = "slow.example.org";
    private static final int CONNECTION_MANAGER_TIMEOUT = 500;
    // one client has 2 connections per host
    private static final int MAX_CONNECTIONS = 2;
    private static final int MAX_FAILURE_DURATION = 5000;
    private static final int TEST_TIMEOUT = 30000;

    //~ Instance fields --------------------------------------------------------

    private SilentHttpServer server;
    private RESTfulSerialInterfaceConnector connector;

    //~ Methods ----------------------------------------------------------------

    /**
     * DOCUMENT ME!
     *
     * @throws  Exception  DOCUMENT ME!
     */
    @Before
    public void setUp() throws Exception {
        server = new SilentHttpServer();
        connector = new RESTfulSerialInterfaceConnector(server.getBaseUrl());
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
     * If all connections of the pool of a host are in use, the requests to this host must fail, but the requests to
     * other hosts must get a connection.
     *
     * @throws  Exception  DOCUMENT ME!
     */
    @Test(timeout = TEST_TIMEOUT)
    public void testFullHostPoolDoesNotBlockOtherHosts() throws Exception {
        configure(TUNNEL_POOL_KEY + "/" + SLOW_HOST, TUNNEL_POOL_KEY);
        assertSlowHostDoesNotBlockOtherHosts();
    }

    /**
     * If only the pool of the action is configured, every host must get its own pool with the settings of the pool of
     * the action.
     *
     * @throws  Exception  DOCUMENT ME!
     */
    @Test(timeout = TEST_TIMEOUT)
    public void testHostPoolIsDerivedFromActionPool() throws Exception {
        configure(TUNNEL_POOL_KEY);
        assertSlowHostDoesNotBlockOtherHosts();
    }

    /**
     * Fills the pool of the slow host. Further requests to the slow host must fail after the connection manager
     * timeout, but a request to another host must get a connection.
     *
     * @throws  Exception  DOCUMENT ME!
     */
    private void assertSlowHostDoesNotBlockOtherHosts() throws Exception {
        for (int i = 0; i < MAX_CONNECTIONS; ++i) {
            executeInBackground("https://SLOW.example.org:6443/arcgis/services/WMSServer");
        }

        server.waitForConnections(MAX_CONNECTIONS);

        final long start = System.currentTimeMillis();

        try {
            execute("https://slow.example.org:6443/arcgis/services/WMSServer");
            fail("the request should fail, because the pool of the host has no free connection");
        } catch (final RemoteException ex) {
            assertTrue("unexpected exception: " + ex, isCausedBy(ex, ConnectionPoolTimeoutException.class));
        }

        final long duration = System.currentTimeMillis() - start;

        assertTrue("the request failed after " + duration + " ms", duration < MAX_FAILURE_DURATION);

        executeInBackground("https://other.example.org/arcgis/services/WMSServer");
        server.waitForConnections(MAX_CONNECTIONS + 1);
    }

    /**
     * Configures a pool with one client for every given path.
     *
     * @param  paths  DOCUMENT ME!
     */
    private void configure(final String... paths) {
        final RestHttpClientConfiguration.PathConfiguration[] pathConfigs =
            new RestHttpClientConfiguration.PathConfiguration[paths.length];

        for (int i = 0; i < paths.length; ++i) {
            pathConfigs[i] = createPathConfiguration(paths[i]);
        }

        final RestHttpClientConfiguration configuration = new RestHttpClientConfiguration();
        configuration.setConfig(pathConfigs);
        JerseyClientCache.getInstance(server.getBaseUrl(), null).applyConfiguration(configuration);
    }

    /**
     * DOCUMENT ME!
     *
     * @param   path  DOCUMENT ME!
     *
     * @return  DOCUMENT ME!
     */
    private static RestHttpClientConfiguration.PathConfiguration createPathConfiguration(final String path) {
        final RestHttpClientConfiguration.PathConfiguration pathConfig =
            new RestHttpClientConfiguration.PathConfiguration();
        pathConfig.setPath(path);
        pathConfig.setPoolSize(1);
        pathConfig.setConnectionManagerTimeout(CONNECTION_MANAGER_TIMEOUT);

        return pathConfig;
    }

    /**
     * DOCUMENT ME!
     *
     * @param   url  DOCUMENT ME!
     *
     * @throws  Exception  DOCUMENT ME!
     */
    private void execute(final String url) throws Exception {
        connector.executeTask(
            null,
            HttpTunnelAction.TASK_NAME,
            "test",
            null,
            ConnectionContext.createDeprecated(),
            new ServerActionParameter<>(HttpTunnelAction.PARAMETER_TYPE.URL.toString(), new URL(url)));
    }

    /**
     * Executes the request in a background thread, because the server never responds.
     *
     * @param  url  DOCUMENT ME!
     */
    private void executeInBackground(final String url) {
        final Thread t = new Thread(new Runnable() {

                    @Override
                    public void run() {
                        try {
                            execute(url);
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
