/***************************************************
*
* cismet GmbH, Saarbruecken, Germany
*
*              ... and it just works.
*
****************************************************/
package de.cismet.cids.utils;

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
 * Tests, that the requests of the HttpTunnelAction to blocked hosts are rejected by the connector without sending
 * them to the server.
 *
 * @author   therter
 * @version  $Revision$, $Date$
 */
public class BlockedTunnelHostTest {

    //~ Static fields/initializers ---------------------------------------------

    private static final String BLOCKED_HOST = "blocked.example.org";
    private static final int TEST_TIMEOUT = 20000;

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

        final RestHttpClientConfiguration configuration = new RestHttpClientConfiguration();
        configuration.setBlockedTunnelHosts(new String[] { " Blocked.Example.org " });
        JerseyClientCache.getInstance(server.getBaseUrl(), null).applyConfiguration(configuration);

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
     * A request of the tunnel action to a blocked host must be rejected without a connection to the server.
     *
     * @throws  Exception  DOCUMENT ME!
     */
    @Test(timeout = TEST_TIMEOUT)
    public void testBlockedHostIsRejected() throws Exception {
        try {
            execute(HttpTunnelAction.TASK_NAME, "https://BLOCKED.example.org:6443/arcgis/services/WMSServer");
            fail("the request to the blocked host should be rejected");
        } catch (final RemoteException ex) {
            assertTrue(ex.getMessage().contains("blocked"));
        }

        assertEquals(0, server.getConnectionCount());
    }

    /**
     * A request of the tunnel action to another host must be sent to the server.
     *
     * @throws  Exception  DOCUMENT ME!
     */
    @Test(timeout = TEST_TIMEOUT)
    public void testOtherHostIsSent() throws Exception {
        executeInBackground(HttpTunnelAction.TASK_NAME, "https://other.example.org/arcgis/services/WMSServer");

        server.waitForConnections(1);
    }

    /**
     * Other server actions must not be blocked, even if they have an url parameter with a blocked host.
     *
     * @throws  Exception  DOCUMENT ME!
     */
    @Test(timeout = TEST_TIMEOUT)
    public void testOtherActionIsSent() throws Exception {
        executeInBackground("otherAction", "https://" + BLOCKED_HOST + "/arcgis/services/WMSServer");

        server.waitForConnections(1);
    }

    /**
     * DOCUMENT ME!
     *
     * @param   taskname  DOCUMENT ME!
     * @param   url       DOCUMENT ME!
     *
     * @throws  Exception  DOCUMENT ME!
     */
    private void execute(final String taskname, final String url) throws Exception {
        connector.executeTask(
            null,
            taskname,
            "test",
            null,
            ConnectionContext.createDeprecated(),
            new ServerActionParameter<>(HttpTunnelAction.PARAMETER_TYPE.URL.toString(), new URL(url)));
    }

    /**
     * Executes the request in a background thread, because the server never responds.
     *
     * @param  taskname  DOCUMENT ME!
     * @param  url       DOCUMENT ME!
     */
    private void executeInBackground(final String taskname, final String url) {
        final Thread t = new Thread(new Runnable() {

                    @Override
                    public void run() {
                        try {
                            execute(taskname, url);
                        } catch (final Exception ex) {
                            // the server never responds
                        }
                    }
                });

        t.setDaemon(true);
        t.start();
    }
}
