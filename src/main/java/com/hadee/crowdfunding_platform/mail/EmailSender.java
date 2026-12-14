package com.hadee.crowdfunding_platform.mail;

// "Something that can send a code". Gmail script today, another service later.
public interface EmailSender {

    void sendCode(String to, String code);
}
