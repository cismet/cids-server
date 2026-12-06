/***************************************************
*
* cismet GmbH, Saarbruecken, Germany
*
*              ... and it just works.
*
****************************************************/
package de.cismet.cids.utils;

import java.io.IOException;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;

import java.util.ArrayList;
import java.util.List;

/**
 * A http server, which accepts connections, but never responds.
 *
 * @author   therter
 * @version  $Revision$, $Date$
 */
public final class SilentHttpServer {

    //~ Instance fields --------------------------------------------------------

    private final ServerSocket serverSocket;
    private final List<Socket> sockets = new ArrayList<>();

    //~ Constructors -----------------------------------------------------------

    /**
     * Creates a new SilentHttpServer object.
     *
     * @throws  IOException  DOCUMENT ME!
     */
    public SilentHttpServer() throws IOException {
        serverSocket = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());

        final Thread acceptThread = new Thread(new Runnable() {

                    @Override
                    public void run() {
                        try {
                            while (!serverSocket.isClosed()) {
                                final Socket socket = serverSocket.accept();

                                synchronized (sockets) {
                                    sockets.add(socket);
                                    sockets.notifyAll();
                                }
                            }
                        } catch (final IOException ex) {
                            // the server was stopped
                        }
                    }
                });

        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    //~ Methods ----------------------------------------------------------------

    /**
     * DOCUMENT ME!
     *
     * @return  DOCUMENT ME!
     */
    public String getBaseUrl() {
        return "http://127.0.0.1:" + serverSocket.getLocalPort() + "/";
    }

    /**
     * DOCUMENT ME!
     *
     * @return  DOCUMENT ME!
     */
    public int getConnectionCount() {
        synchronized (sockets) {
            return sockets.size();
        }
    }

    /**
     * Waits, until the given number of connections was accepted.
     *
     * @param   count  DOCUMENT ME!
     *
     * @throws  InterruptedException  DOCUMENT ME!
     */
    public void waitForConnections(final int count) throws InterruptedException {
        synchronized (sockets) {
            while (sockets.size() < count) {
                sockets.wait();
            }
        }
    }

    /**
     * DOCUMENT ME!
     */
    public void stop() {
        try {
            serverSocket.close();
        } catch (final IOException ex) {
            // nothing to do
        }

        synchronized (sockets) {
            for (final Socket socket : sockets) {
                try {
                    socket.close();
                } catch (final IOException ex) {
                    // nothing to do
                }
            }
        }
    }
}
