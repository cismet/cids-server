/***************************************************
*
* cismet GmbH, Saarbruecken, Germany
*
*              ... and it just works.
*
****************************************************/
/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package de.cismet.cids.utils;

import lombok.Getter;
import lombok.Setter;

/**
 * DOCUMENT ME!
 *
 * @author   therter
 * @version  $Revision$, $Date$
 */
@Getter
@Setter
public class RestHttpClientConfiguration {

    //~ Instance fields --------------------------------------------------------

    Integer defaultPoolSize;
    Integer defaultReadTimeout;
    Integer defaultConnectionManagerTimeout;
    Integer idleConnectionTimeout;
    PathConfiguration[] config;
    String[] rootResources;
    // the requests of the HttpTunnelAction to these hosts will be rejected without sending them to the server
    String[] blockedTunnelHosts;

    //~ Inner Classes ----------------------------------------------------------

    /**
     * DOCUMENT ME!
     *
     * @version  $Revision$, $Date$
     */
    @Getter
    @Setter
    public static class PathConfiguration {

        //~ Instance fields ----------------------------------------------------

        private String path;
        private Integer poolSize;
        private Integer readTimeout;
        private Integer connectionManagerTimeout;
    }
}
