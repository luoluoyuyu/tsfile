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

package org.apache.tsfile.encoding.encoder;

import org.apache.tsfile.file.metadata.enums.TSEncoding;
import org.apache.tsfile.i18n.Messages;
import org.apache.tsfile.utils.Binary;
import org.apache.tsfile.utils.ReadWriteForEncodingUtils;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * An encoder implementing dictionary encoding.
 *
 * <pre>Encoding format: {@code
 * <map> <indexes>
 * <map> := <map length> <map data>
 * <map data> := [<entry size><entry data>]...
 * <indexes> := [<index>]...
 * }</pre>
 */
public class DictionaryEncoder extends Encoder {
  private static final Logger logger = LoggerFactory.getLogger(DictionaryEncoder.class);

  private static final int INITIAL_CAPACITY = 64;

  // Open addressing map from value to index. It avoids the HashMap node and Integer allocations
  // that dominated the dictionary encoder's allocation when every value is a new key.
  private Binary[] keys;
  private int[] keyIndexes;
  private int size;

  private final List<Binary> indexEntry;
  private final IntRleEncoder valuesEncoder;
  private long mapSize;

  public DictionaryEncoder() {
    super(TSEncoding.DICTIONARY);

    keys = new Binary[INITIAL_CAPACITY];
    keyIndexes = new int[INITIAL_CAPACITY];
    indexEntry = new ArrayList<>();
    valuesEncoder = new IntRleEncoder();
    mapSize = 0;
  }

  @Override
  public void encode(Binary value, ByteArrayOutputStream out) {
    int slot = findSlot(value);
    int index;
    if (slot < 0) {
      slot = ~slot;
      index = size;
      keys[slot] = value;
      keyIndexes[slot] = index;
      indexEntry.add(value);
      mapSize += value.getLength();
      size++;
      if (size * 4 >= keys.length * 3) {
        rehash();
      }
    } else {
      index = keyIndexes[slot];
    }
    valuesEncoder.encode(index, out);
  }

  /** Returns the slot of {@code value}, or {@code ~insertionSlot} when it is absent. */
  private int findSlot(Binary value) {
    int hash = value.hashCode();
    hash ^= (hash >>> 16);
    int mask = keys.length - 1;
    int slot = hash & mask;
    while (true) {
      Binary key = keys[slot];
      if (key == null) {
        return ~slot;
      }
      if (key.equals(value)) {
        return slot;
      }
      slot = (slot + 1) & mask;
    }
  }

  private void rehash() {
    Binary[] oldKeys = keys;
    int[] oldIndexes = keyIndexes;
    keys = new Binary[oldKeys.length << 1];
    keyIndexes = new int[keys.length];
    for (int i = 0; i < oldKeys.length; i++) {
      Binary key = oldKeys[i];
      if (key != null) {
        int slot = findSlot(key);
        if (slot < 0) {
          slot = ~slot;
        }
        keys[slot] = key;
        keyIndexes[slot] = oldIndexes[i];
      }
    }
  }

  @Override
  public void flush(ByteArrayOutputStream out) {
    try {
      writeMap(out);
      writeEncodedData(out);
    } catch (IOException e) {
      logger.error(Messages.get("log.encoding.dictionary_encoder_flush_error"), e);
    }
    reset();
  }

  @Override
  public int getOneItemMaxSize() {
    // map + one encoded value = (map size + map value) + one encoded value = (4 + 4) + 4
    return 12;
  }

  @Override
  public long getMaxByteSize() {
    // has max size when when all points are unique
    return 4 + mapSize + valuesEncoder.getMaxByteSize();
  }

  private void writeMap(ByteArrayOutputStream out) throws IOException {
    ReadWriteForEncodingUtils.writeVarInt(indexEntry.size(), out);
    for (Binary value : indexEntry) {
      ReadWriteForEncodingUtils.writeVarInt(value.getLength(), out);
      out.write(value.getValues());
    }
  }

  private void writeEncodedData(ByteArrayOutputStream out) throws IOException {
    valuesEncoder.flush(out);
  }

  private void reset() {
    if (size > 0) {
      Arrays.fill(keys, null);
    }
    size = 0;
    indexEntry.clear();
    valuesEncoder.reset();
    mapSize = 0;
  }
}
