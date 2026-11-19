/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.tsfile.write.page;

import java.nio.ByteBuffer;

/**
 * Reusable scratch buffers for building a page body.
 *
 * <p>A page writer owns one instance, so the uncompressed page buffer and the compressor output
 * buffer are reused across the pages of a chunk instead of being allocated per page. The buffers
 * are only valid until the page body has been copied into the chunk buffer; callers must not retain
 * them. Reusing them keeps the produced page and chunk bytes unchanged.
 */
final class PageBodyBuffer {

  private ByteBuffer uncompressed;
  private byte[] compressed;

  /** Returns a cleared heap buffer with at least {@code capacity} bytes. */
  ByteBuffer uncompressed(int capacity) {
    if (uncompressed == null || uncompressed.capacity() < capacity) {
      uncompressed = ByteBuffer.allocate(capacity);
    } else {
      uncompressed.clear();
    }
    return uncompressed;
  }

  /** Returns an output array with at least {@code capacity} bytes for the compressor. */
  byte[] compressed(int capacity) {
    if (compressed == null || compressed.length < capacity) {
      compressed = new byte[capacity];
    }
    return compressed;
  }
}
