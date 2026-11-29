package org.ppsspp.proto;

import java.io.InputStream;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Clean Java stub for TombstoneProtos to allow PpssppActivity to compile without requiring protoc.
 */
public final class TombstoneProtos {
    private TombstoneProtos() {}

    public static final class Tombstone {
        public static Tombstone parseFrom(InputStream is) {
            return new Tombstone();
        }

        public String getAbortMessage() {
            return "";
        }

        public List<Cause> getCausesList() {
            return Collections.emptyList();
        }

        public int getTid() {
            return 0;
        }

        public Map<Integer, Thread> getThreadsMap() {
            return Collections.emptyMap();
        }
    }

    public static final class Cause {
        public String getHumanReadable() {
            return "";
        }
    }

    public static final class Thread {
        public int getCurrentBacktraceCount() {
            return 0;
        }

        public BacktraceFrame getCurrentBacktrace(int i) {
            return new BacktraceFrame();
        }
    }

    public static final class BacktraceFrame {
        public String getFunctionName() {
            return null;
        }

        public long getRelPc() {
            return 0L;
        }

        public String getFileName() {
            return "";
        }

        public long getFunctionOffset() {
            return 0L;
        }
    }
}
