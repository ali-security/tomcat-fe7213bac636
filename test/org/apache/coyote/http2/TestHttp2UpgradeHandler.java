/*
 *  Licensed to the Apache Software Foundation (ASF) under one or more
 *  contributor license agreements.  See the NOTICE file distributed with
 *  this work for additional information regarding copyright ownership.
 *  The ASF licenses this file to You under the Apache License, Version 2.0
 *  (the "License"); you may not use this file except in compliance with
 *  the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package org.apache.coyote.http2;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import org.junit.Assert;
import org.junit.Assume;
import org.junit.Test;

import org.apache.catalina.Context;
import org.apache.catalina.startup.Tomcat;

public class TestHttp2UpgradeHandler extends Http2TestBase {

    // https://bz.apache.org/bugzilla/show_bug.cgi?id=60970
    @Test
    public void testLargeHeader() throws Exception {
        enableHttp2();

        Tomcat tomcat = getTomcatInstance();

        Context ctxt = tomcat.addContext("", null);
        Tomcat.addServlet(ctxt, "simple", new SimpleServlet());
        ctxt.addServletMappingDecoded("/simple", "simple");
        Tomcat.addServlet(ctxt, "large", new LargeHeaderServlet());
        ctxt.addServletMappingDecoded("/large", "large");

        tomcat.start();

        openClientConnection();
        doHttpUpgrade();
        sendClientPreface();
        validateHttp2InitialResponse();

        byte[] frameHeader = new byte[9];
        ByteBuffer headersPayload = ByteBuffer.allocate(128);
        buildGetRequest(frameHeader, headersPayload, null, 3, "/large");
        writeFrame(frameHeader, headersPayload);

        // Headers
        parser.readFrame(true);
        parser.readFrame(true);
        // Body
        parser.readFrame(true);

        Assert.assertEquals(
                "3-HeadersStart\n" +
                "3-Header-[:status]-[200]\n" +
                "3-Header-[x-ignore]-[...]\n" +
                "3-Header-[content-type]-[text/plain;charset=UTF-8]\n" +
                "3-Header-[content-length]-[2]\n" +
                "3-Header-[date]-[Wed, 11 Nov 2015 19:18:42 GMT]\n" +
                "3-HeadersEnd\n" +
                "3-Body-2\n" +
                "3-EndOfStream\n", output.getTrace());
    }


    /*
     * A stream that is reset because the client sent too many headers must not
     * be removed from the count of active streams unless it was added to it.
     * If it is, the count is too low and the maximum number of concurrent
     * streams is no longer enforced.
     */
    @Test
    public void testActiveStreamCountExcessiveHeadersMaxConcurrentStreams() throws Exception {

        enableHttp2(1);
        http2Protocol.setMaxHeaderCount(10);
        configureAndStartWebApplication();
        openClientConnection();
        doHttpUpgrade();
        sendClientPreface();
        validateHttp2InitialResponseMaxConcurrentStreams1();

        byte[] frameHeader = new byte[9];
        ByteBuffer headersPayload = ByteBuffer.allocate(1024);

        sendExcessiveHeadersRequest(frameHeader, headersPayload, 3);

        // Open a stream that remains active as the request body never arrives
        byte[] dataFrameHeader = new byte[9];
        ByteBuffer dataFramePayload = ByteBuffer.allocate(128);
        buildPostRequest(frameHeader, headersPayload, false, dataFrameHeader, dataFramePayload, null, 5);
        writeFrame(frameHeader, headersPayload);
        headersPayload.clear();
        dataFramePayload.clear();

        // A second concurrent stream exceeds the limit and must be refused
        buildPostRequest(frameHeader, headersPayload, false, dataFrameHeader, dataFramePayload, null, 7);
        writeFrame(frameHeader, headersPayload);

        parser.readFrame(true);
        Assert.assertEquals("7-RST-[" + Http2Error.REFUSED_STREAM.getCode() + "]\n", output.getTrace());
    }


    /*
     * A stream that is reset because the client sent too many headers must not
     * leave the connection with an infinite timeout. Once there are no active
     * streams the connection must be closed when the keep-alive timeout expires.
     */
    @Test
    public void testActiveStreamCountExcessiveHeadersKeepAliveTimeout() throws Exception {

        // With async IO, this version never registers the connection with the
        // protocol's async timeout thread so the connection timeout is not
        // enforced, whatever the count of active streams. Only the APR
        // connector does not use async IO.
        Assume.assumeTrue("Connection timeout is not enforced with async IO", getProtocol().contains("Apr"));

        enableHttp2();
        http2Protocol.setKeepAliveTimeout(4000);
        http2Protocol.setMaxHeaderCount(10);
        configureAndStartWebApplication();
        openClientConnection();
        doHttpUpgrade();
        sendClientPreface();
        validateHttp2InitialResponse();

        byte[] frameHeader = new byte[9];
        ByteBuffer headersPayload = ByteBuffer.allocate(1024);

        sendExcessiveHeadersRequest(frameHeader, headersPayload, 3);

        // No streams are active so the keep-alive timeout applies and the
        // connection must be closed once it expires.
        parser.readFrame(true);
        while (output.getTrace().startsWith("0-Ping-")) {
            output.clearTrace();
            parser.readFrame(true);
        }
        Assert.assertTrue(output.getTrace(), output.getTrace().startsWith("0-Goaway-"));
    }


    /*
     * A stream created by a PRIORITY frame is not active until the HEADERS
     * frame is received. It must be added to the count of active streams at
     * that point else it is removed from the count without having been added
     * to it.
     */
    @Test
    public void testActiveStreamCountPriorityBeforeHeaders() throws Exception {

        enableHttp2(1);
        configureAndStartWebApplication();
        openClientConnection();
        doHttpUpgrade();
        sendClientPreface();
        validateHttp2InitialResponseMaxConcurrentStreams1();

        sendPriority(3, 0, 15);
        sendSimpleGetRequest(3);
        readSimpleGetResponse();
        Assert.assertEquals(getSimpleResponseTrace(3), output.getTrace());
        output.clearTrace();

        byte[] frameHeader = new byte[9];
        ByteBuffer headersPayload = ByteBuffer.allocate(128);
        byte[] dataFrameHeader = new byte[9];
        ByteBuffer dataFramePayload = ByteBuffer.allocate(128);

        // Open a stream that remains active as the request body never arrives
        buildPostRequest(frameHeader, headersPayload, false, dataFrameHeader, dataFramePayload, null, 5);
        writeFrame(frameHeader, headersPayload);
        headersPayload.clear();
        dataFramePayload.clear();

        // A second concurrent stream exceeds the limit and must be refused
        buildPostRequest(frameHeader, headersPayload, false, dataFrameHeader, dataFramePayload, null, 7);
        writeFrame(frameHeader, headersPayload);

        parser.readFrame(true);
        Assert.assertEquals("7-RST-[" + Http2Error.REFUSED_STREAM.getCode() + "]\n", output.getTrace());
    }


    private void sendExcessiveHeadersRequest(byte[] frameHeader, ByteBuffer headersPayload, int streamId)
            throws Exception {
        List<Header> headers = new ArrayList<>();
        headers.add(new Header(":method", "GET"));
        headers.add(new Header(":scheme", "http"));
        headers.add(new Header(":path", "/simple"));
        headers.add(new Header(":authority", "localhost:" + getPort()));
        for (int i = 0; i < 20; i++) {
            headers.add(new Header("x-tomcattest-" + i, "value"));
        }
        buildGetRequest(frameHeader, headersPayload, null, headers, streamId);
        writeFrame(frameHeader, headersPayload);
        headersPayload.clear();

        // The stream is reset as the header count limit is exceeded
        parser.readFrame(true);
        Assert.assertEquals(streamId + "-RST-[" + Http2Error.ENHANCE_YOUR_CALM.getCode() + "]\n",
                output.getTrace());
        output.clearTrace();
    }


    /*
     * validateHttp2InitialResponse() with a server setting of one concurrent
     * stream (Http2TestBase has no form that takes the setting).
     */
    private void validateHttp2InitialResponseMaxConcurrentStreams1() throws Exception {
        parser.readFrame(true);
        parser.readFrame(true);
        parser.readFrame(true);
        parser.readFrame(true);
        parser.readFrame(true);

        Assert.assertEquals("0-Settings-[3]-[1]\n" +
                "0-Settings-End\n" +
                "0-Settings-Ack\n" +
                "0-Ping-[0,0,0,0,0,0,0,1]\n" +
                getSimpleResponseTrace(1)
                , output.getTrace());
        output.clearTrace();
    }
}
