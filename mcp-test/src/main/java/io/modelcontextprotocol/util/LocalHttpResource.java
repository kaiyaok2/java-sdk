/*
 * Copyright 2025-2025 the original author or authors.
 */

package io.modelcontextprotocol.util;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;

import com.sun.net.httpserver.HttpServer;

/**
 * A small text document served over HTTP from the local machine, for tests that make a
 * blocking call to a remote service from inside a tool handler or a client consumer.
 * Using a local server keeps such tests independent of internet access and of the speed
 * of an external host.
 */
public final class LocalHttpResource {

	/** The body served at {@link #uri()}. */
	public static final String BODY = "# MCP Java SDK\n\nLocal test document.\n";

	private static volatile URI uri;

	private LocalHttpResource() {
	}

	/**
	 * Returns the URI of the document, starting the server on a free loopback port the
	 * first time it is called. The server runs until the JVM exits.
	 * @return the URI of the document
	 */
	public static URI uri() {
		if (uri == null) {
			synchronized (LocalHttpResource.class) {
				if (uri == null) {
					uri = start();
				}
			}
		}
		return uri;
	}

	private static URI start() {
		HttpServer[] server = new HttpServer[1];
		IOException[] failure = new IOException[1];
		// The server's dispatcher thread inherits the daemon status of the thread that
		// starts it, so start it from a daemon thread to never keep the JVM alive.
		Thread starter = new Thread(() -> {
			try {
				server[0] = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
				server[0].createContext("/README.md", exchange -> {
					byte[] body = BODY.getBytes(StandardCharsets.UTF_8);
					exchange.getResponseHeaders().add("Content-Type", "text/markdown; charset=utf-8");
					exchange.sendResponseHeaders(200, body.length);
					try (OutputStream out = exchange.getResponseBody()) {
						out.write(body);
					}
				});
				server[0].start();
			}
			catch (IOException e) {
				failure[0] = e;
			}
		}, "local-http-resource-starter");
		starter.setDaemon(true);
		starter.start();
		try {
			starter.join();
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Interrupted while starting the local HTTP server", e);
		}
		if (failure[0] != null) {
			throw new UncheckedIOException("Could not start the local HTTP server", failure[0]);
		}
		InetSocketAddress address = server[0].getAddress();
		String host = address.getAddress().getHostAddress();
		return URI.create(
				"http://" + (host.contains(":") ? "[" + host + "]" : host) + ":" + address.getPort() + "/README.md");
	}

}
