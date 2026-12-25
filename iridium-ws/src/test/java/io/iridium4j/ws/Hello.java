package io.iridium4j.ws;

import io.iridium4j.Message;

@Message("hello")
record Hello(String text) {
}
