package eu.siacs.conversations.crypto.omemo2;

/** Any OMEMO 2 failure: malformed input, failed authentication or missing key material. */
public class Omemo2Exception extends RuntimeException {

    public Omemo2Exception(final String message) {
        super(message);
    }

    public Omemo2Exception(final String message, final Throwable cause) {
        super(message, cause);
    }
}
