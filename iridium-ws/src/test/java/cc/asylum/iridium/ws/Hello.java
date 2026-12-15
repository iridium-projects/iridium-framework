package cc.asylum.iridium.ws;

import cc.asylum.iridium.Message;

@Message("hello")
record Hello(String text) {
}
