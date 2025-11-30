package org.embulk.spi.util;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;

/**
 * A {@link BufferedReader} that can specify line delimiter character from any one of CR, LF and CRLF.
 * If not specified, use original {@link BufferedReader}.
 *
 * This class is not thread-safe.
 */
@Deprecated  // Externalized to embulk-util-text
class LineReader extends BufferedReader {
    private static final int UNREAD = -1;
    private final LineDelimiter lineDelimiter;
    private final char[] buffer;
    private int offset;
    private int charsRead;

    static BufferedReader of(Reader reader, LineDelimiter lineDelimiter, int bufferSize) {
        if (lineDelimiter == null) {
            return new BufferedReader(reader);
        }
        return new LineReader(reader, lineDelimiter, bufferSize);
    }

    private LineReader(Reader reader, LineDelimiter lineDelimiter, int bufferSize) {
        super(reader);
        this.lineDelimiter = lineDelimiter;
        this.buffer = new char[bufferSize];
        this.offset = UNREAD;
        this.charsRead = 0;
    }

    @Override public String readLine() throws IOException {
	StringBuilder sb = new StringBuilder();
	while (true) {
		// If there is no buffered data left to read, fill the buffer
		if (offset >= charsRead - 1) {
			int r = super.read(this.buffer, 0, this.buffer.length);
			if (r == -1) {
				// EOF
				if (sb.length() == 0) {
					return null;
				}
				return sb.toString();
			}
			this.charsRead = r;
			this.offset = UNREAD; // so next char read will set offset to 0
		}

		// advance to next char in buffer
		this.offset++;
		char c = this.buffer[this.offset];

		if (this.lineDelimiter == LineDelimiter.CR) {
			if (c == '\r') {
				return sb.toString();
			} else {
				sb.append(c);
			}
		} else if (this.lineDelimiter == LineDelimiter.LF) {
			if (c == '\n') {
				return sb.toString();
			} else {
				sb.append(c);
			}
		} else { // CRLF
			if (c == '\r') {
				Character next = readNext();
				if (next != null && next == '\n') {
					// consume the '\n'
					if (this.offset < this.charsRead - 1) {
						// next is in our buffer, advance offset to consume it
						this.offset++;
					} else {
						// next is not in buffer, actually read one char from underlying reader to consume it
						// Use super.read() to advance the underlying reader.
						super.read();
					}
					return sb.toString();
				} else {
					// not a CRLF delimiter, treat '\r' as regular char
					sb.append(c);
				}
			} else {
				// For CRLF mode, lone '\n' is not a delimiter (only CRLF is). Append all other chars.
				sb.append(c);
			}
		}
	}
    }

    private Character readNext() throws IOException {
        if (offset < charsRead - 1) {
            // From buffer
            return buffer[offset + 1];
        }
        // From reader
        this.mark(1);
        char[] tmp = new char[1];
        final int read = this.read(tmp);
        this.reset();
        if (read == -1) {
            return null;
        }
        return tmp[0];
    }
}
