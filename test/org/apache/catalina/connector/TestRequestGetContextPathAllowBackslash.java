/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.apache.catalina.connector;

import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * Tests for {@link Request#getContextPath()} when the connector allows a
 * backslash.
 */
public class TestRequestGetContextPathAllowBackslash {

    @BeforeClass
    public static void setup() {
        System.setProperty("org.apache.catalina.connector.CoyoteAdapter.ALLOW_BACKSLASH", "true");
        Assert.assertTrue(CoyoteAdapter.ALLOW_BACKSLASH);
    }


    @Test
    public void testGetContextPathEncodedReverseSolidus() {
        TestRequestGetContextPath.doTestGetContextPath("/examples", "/x%5c..%5cexamples%5casync",
                "/x%5c..%5cexamples");
        TestRequestGetContextPath.doTestGetContextPath("/examples", "/examples%5casync", "/examples");
        TestRequestGetContextPath.doTestGetContextPath("/examples", "/examples%5C..%5Cexamples%5Casync",
                "/examples%5C..%5Cexamples");
        TestRequestGetContextPath.doTestGetContextPath("/a/b", "/a%5cb/c", "/a%5cb");
    }


    @Test
    public void testGetContextPathReverseSolidus() {
        TestRequestGetContextPath.doTestGetContextPath("/examples", "/x\\..\\examples\\async", "/x\\..\\examples");
        TestRequestGetContextPath.doTestGetContextPath("/examples", "/examples\\async", "/examples");
    }


    @Test
    public void testGetContextPathEncodedReverseSolidusInPathParameter() {
        TestRequestGetContextPath.doTestGetContextPath("/test", "/test;v=%5cignored/target", "/test;v=%5cignored");
    }
}
