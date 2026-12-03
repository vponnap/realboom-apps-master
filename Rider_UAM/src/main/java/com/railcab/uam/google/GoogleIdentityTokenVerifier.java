package com.railcab.uam.google;

public interface GoogleIdentityTokenVerifier {
    GoogleIdentity verify(String idToken);
}
