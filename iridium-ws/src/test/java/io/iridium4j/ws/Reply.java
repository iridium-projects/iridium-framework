package io.iridium4j.ws;

import io.iridium4j.Message;

@Message("reply")
record Reply(String text) {
}
