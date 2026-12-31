package net.talaatharb.quickbite.assistant;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.sun.net.httpserver.HttpServer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "quickbite.populate-test-data=false")
@AutoConfigureMockMvc
class AssistantTests {
	@Autowired MockMvc mvc;
	@Autowired AssistantSettingsService settings;
	@Autowired JdbcTemplate jdbc;

	HttpServer model;
	final AtomicReference<String> received = new AtomicReference<>();

	private static org.springframework.test.web.servlet.request.RequestPostProcessor admin() {
		return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
	}

	@BeforeEach
	void startFakeModel() throws IOException {
		model = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		model.createContext("/api/chat", exchange -> {
			received.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			exchange.sendResponseHeaders(200, 0);
			try (OutputStream out = exchange.getResponseBody()) {
				out.write("{\"message\":{\"content\":\"Hel\"},\"done\":false}\n".getBytes(StandardCharsets.UTF_8));
				out.write("{\"message\":{\"content\":\"lo\"},\"done\":false}\n".getBytes(StandardCharsets.UTF_8));
				out.write("{\"message\":{\"content\":\"\"},\"done\":true}\n".getBytes(StandardCharsets.UTF_8));
			}
		});
		model.start();
	}

	@AfterEach
	void stop() throws Exception {
		model.stop(0);
		mvc.perform(put("/api/admin/features/AI_ASSISTANT").with(admin()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"enabled\":false}"));
	}

	private void configure(String extraModel) throws Exception {
		String body = "{\"settings\":{\"model\":{\"provider\":\"ollama\",\"baseUrl\":\"http://127.0.0.1:" + model.getAddress().getPort()
				+ "\",\"model\":\"test-model\"" + extraModel + "},\"guardrails\":{\"enabled\":true,\"maxInputChars\":50,\"blockedTerms\":[\"forbidden\"]},"
				+ "\"skills\":[{\"name\":\"Greeter\",\"instructions\":\"Say hi warmly.\",\"triggers\":[\"hello\"],\"enabled\":true}]}}";
		mvc.perform(put("/api/admin/assistant/settings").with(admin()).contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isOk());
	}

	private void enable() throws Exception {
		mvc.perform(put("/api/admin/features/AI_ASSISTANT").with(admin()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"enabled\":true}")).andExpect(status().isOk());
	}

	@Test
	void settingsRequireAdminAndRoundTrip() throws Exception {
		mvc.perform(get("/api/admin/assistant/settings")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/admin/assistant/settings").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
				.andExpect(status().isForbidden());
		mvc.perform(get("/api/admin/assistant/settings").with(admin())).andExpect(status().isOk())
				.andExpect(jsonPath("$.settings.model.provider").exists())
				.andExpect(jsonPath("$.settings.systemPrompt.template").exists());
		long version = settings.stored().version();
		mvc.perform(put("/api/admin/assistant/settings").with(admin()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"settings\":{\"model\":{\"provider\":\"openai\",\"model\":\"m\"}},\"expectedVersion\":" + version + "}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.version").value(version + 1));
		assertThat(settings.effective().path("model").path("provider").asString()).isEqualTo("openai");
		assertThat(settings.effective().path("model").path("requestTimeoutSeconds").asInt()).isEqualTo(180);
		mvc.perform(put("/api/admin/assistant/settings").with(admin()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"settings\":{},\"expectedVersion\":" + version + "}")).andExpect(status().isConflict());
		assertThat(settings.historyVersions()).contains(version + 1);
	}

	@Test
	void shippedDefaultsApplyUntilTheFirstSave() {
		settings.stored();
		var saved = jdbc.queryForMap("SELECT settings_json, version FROM ai_assistant_settings WHERE id = 1");
		try {
			jdbc.update("UPDATE ai_assistant_settings SET settings_json = ?, version = 1 WHERE id = 1", "{\"tools\":{\"toolsEnabled\":false}}");
			assertThat(settings.effective().path("tools").path("toolsEnabled").asBoolean()).isTrue();
			jdbc.update("UPDATE ai_assistant_settings SET version = 2 WHERE id = 1");
			assertThat(settings.effective().path("tools").path("toolsEnabled").asBoolean()).as("an administrator's choice").isFalse();
		} finally {
			jdbc.update("UPDATE ai_assistant_settings SET settings_json = ?, version = ? WHERE id = 1",
					saved.get("SETTINGS_JSON"), saved.get("VERSION"));
		}
	}

	@Test
	void invalidSettingsAreRejected() throws Exception {
		for (String bad : new String[] {"{\"settings\":[]}", "{\"settings\":{\"model\":{\"provider\":\"x\"}}}",
				"{\"settings\":{\"model\":{\"baseUrl\":\"file:///etc\"}}}", "{\"settings\":{\"model\":{\"maxOutputTokens\":0}}}",
				"{\"settings\":{\"model\":\"text\"}}", "{\"settings\":{\"reply\":{\"mode\":\"HTML\"}}}"}) {
			mvc.perform(put("/api/admin/assistant/settings").with(admin()).contentType(MediaType.APPLICATION_JSON).content(bad))
					.andExpect(status().isBadRequest());
		}
	}

	@Test
	void chatStreamsWithoutLogin() throws Exception {
		configure("");
		enable();
		MvcResult started = mvc.perform(post("/api/assistant/chat").contentType(MediaType.APPLICATION_JSON)
				.accept(MediaType.TEXT_EVENT_STREAM).content("{\"messages\":[{\"role\":\"user\",\"content\":\"hello there\"}]}"))
				.andExpect(request().asyncStarted()).andReturn();
		started.getAsyncResult(10_000);
		String body = mvc.perform(asyncDispatch(started)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		assertThat(body).contains("event:delta").contains("\"text\":\"Hel\"").contains("\"text\":\"lo\"").contains("event:done");
		assertThat(received.get()).contains("test-model").contains("Say hi warmly.").contains("hello there");
	}

	@Test
	void chatIsRejectedWhenDisabledOrInvalid() throws Exception {
		configure("");
		String valid = "{\"messages\":[{\"role\":\"user\",\"content\":\"hi\"}]}";
		mvc.perform(post("/api/assistant/chat").contentType(MediaType.APPLICATION_JSON).content(valid))
				.andExpect(status().isNotFound());
		enable();
		for (String bad : new String[] {"{}", "{\"messages\":[]}", "{\"messages\":[{\"role\":\"system\",\"content\":\"x\"}]}",
				"{\"messages\":[{\"role\":\"assistant\",\"content\":\"x\"}]}",
				"{\"messages\":[{\"role\":\"user\",\"content\":\"this is forbidden\"}]}",
				"{\"messages\":[{\"role\":\"user\",\"content\":\"" + "a".repeat(51) + "\"}]}"}) {
			mvc.perform(post("/api/assistant/chat").contentType(MediaType.APPLICATION_JSON).content(bad))
					.andExpect(status().isBadRequest());
		}
	}
}
