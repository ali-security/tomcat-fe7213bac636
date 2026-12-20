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
package org.apache.tomcat.util.http;

import org.junit.Assert;
import org.junit.Test;

/*
 * Normalization of a path must scale linearly with the length of the path.
 * Paths with long runs of '/' or many "/./" or "/../" segments must not be
 * processed in O(n^2) time.
 */
public class TestRequestUtilNormalizeLongPath {

    private static final int COUNT = 200000;

    // Normalizing any of the paths below in linear time takes a few
    // milliseconds. The previous implementation took many minutes.
    private static final long TIMEOUT = 20000;


    @Test(timeout = TIMEOUT)
    public void testManySlashes() {
        StringBuilder path = new StringBuilder();
        repeat(path, "/", COUNT);
        path.append("a");
        repeat(path, "/", COUNT);
        path.append("b");
        Assert.assertEquals("/a/b", RequestUtil.normalize(path.toString()));
    }


    @Test(timeout = TIMEOUT)
    public void testManySlashesTrailing() {
        StringBuilder path = new StringBuilder("/a");
        repeat(path, "/", COUNT);
        Assert.assertEquals("/a/", RequestUtil.normalize(path.toString()));
    }


    @Test(timeout = TIMEOUT)
    public void testManyDotSegments() {
        StringBuilder path = new StringBuilder();
        repeat(path, "/.", COUNT);
        path.append("/a");
        Assert.assertEquals("/a", RequestUtil.normalize(path.toString()));
    }


    @Test(timeout = TIMEOUT)
    public void testManyDotDotSegments() {
        StringBuilder path = new StringBuilder();
        repeat(path, "/a/..", COUNT);
        path.append("/b");
        Assert.assertEquals("/b", RequestUtil.normalize(path.toString()));
    }


    @Test(timeout = TIMEOUT)
    public void testManyNestedDotDotSegments() {
        StringBuilder path = new StringBuilder();
        repeat(path, "/a", COUNT);
        repeat(path, "/..", COUNT);
        path.append("/b");
        Assert.assertEquals("/b", RequestUtil.normalize(path.toString()));
    }


    @Test(timeout = TIMEOUT)
    public void testManyDotDotSegmentsOutsideContext() {
        StringBuilder path = new StringBuilder();
        repeat(path, "/a", COUNT);
        repeat(path, "/..", COUNT + 1);
        path.append("/b");
        Assert.assertNull(RequestUtil.normalize(path.toString()));
    }


    @Test(timeout = TIMEOUT)
    public void testManyMixedSegments() {
        StringBuilder path = new StringBuilder();
        repeat(path, "//./a/b/../", COUNT);
        Assert.assertEquals(buildExpectedMixed(), RequestUtil.normalize(path.toString()));
    }


    private static String buildExpectedMixed() {
        StringBuilder expected = new StringBuilder();
        repeat(expected, "/a", COUNT);
        expected.append('/');
        return expected.toString();
    }


    private static void repeat(StringBuilder sb, String s, int count) {
        for (int i = 0; i < count; i++) {
            sb.append(s);
        }
    }
}
