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
            // Peek the next character without consuming.
            Character next = readNext();

            // If no more characters available.
            if (next == null) {
                return sb.length() == 0 ? null : sb.toString();
            }

            boolean isDelimiter = false;

            if (lineDelimiter == LineDelimiter.LF) {
                if (next == '\n') {
                    isDelimiter = true;
                }
            } else if (lineDelimiter == LineDelimiter.CR) {
                if (next == '\r') {
                    isDelimiter = true;
                }
            } else {  // CRLF
                if (next == '\r') {
                    // Need to check if the following character is LF.
                    Character second;
                    if (offset + 2 <= charsRead - 1) {
                        // Both next and the following character are in our buffer.
                        second = buffer[offset + 2];
                    } else if (offset + 1 <= charsRead - 1) {
                        // The next character is in our buffer, the following is in the underlying reader.
                        this.mark(1);
                        char[] tmp = new char[1];
                        int r = this.read(tmp, 0, 1);
                        this.reset();
                        second = (r == -1) ? null : tmp[0];
                    } else {
                        // Both next characters are in the underlying reader.
                        this.mark(2);
                        char[] tmp = new char[2];
                        int r = this.read(tmp, 0, 2);
                        this.reset();
                        second = (r >= 2) ? tmp[1] : null;
                    }

                    if (second != null && second == '\n') {
                        // Consume CR and LF, then return the line.
                        // Consume CR
                        if (offset < charsRead - 1) {
                            offset++;
                        } else {
                            int r = super.read(buffer, 0, buffer.length);
                            if (r == -1) {
                                return sb.toString();
                            }
                            charsRead = r;
                            offset = 0;
                        }
                        // Consume LF
                        if (offset < charsRead - 1) {
                            offset++;
                        } else {
                            int r = super.read(buffer, 0, buffer.length);
                            if (r == -1) {
                                return sb.toString();
                            }
                            charsRead = r;
                            offset = 0;
                        }
                        return sb.toString();
                    }
                }
            }

            if (isDelimiter) {
                // Consume the delimiter character and return the current line.
                if (offset < charsRead - 1) {
                    offset++;
                } else {
                    int r = super.read(buffer, 0, buffer.length);
                    if (r == -1) {
                        return sb.toString();
                    }
                    charsRead = r;
                    offset = 0;
                }
                return sb.toString();
            }

            // Not a delimiter: consume the character and append to the line.
            Character consumed;
            if (offset < charsRead - 1) {
                offset++;
                consumed = buffer[offset];
            } else {
                int r = super.read(buffer, 0, buffer.length);
                if (r == -1) {
                    // EOF reached unexpectedly; return what we have.
                    return sb.length() == 0 ? null : sb.toString();
                }
                charsRead = r;
                offset = 0;
                consumed = buffer[0];
            }
            sb.append(consumed.charValue());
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
