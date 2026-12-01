package com.example.conversationHub;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ConversationHubApplicationTests {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void contextLoads() {
	}

	@Test
	void legalPagesRenderInEnglishAndSwahiliForAnonymousVisitors() throws Exception {
		mockMvc.perform(get("/privacy-policy").param("lang", "en"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("ConversationHub respects your privacy. We collect only information necessary to provide accounts, connect users with service providers, and facilitate appointment requests. Information may be shared with relevant providers to process requests or disclosed when legally required. We apply reasonable safeguards to protect user information. Users should avoid submitting unnecessary sensitive information. By using the platform, you acknowledge this policy.")));

		mockMvc.perform(get("/privacy-policy").param("lang", "sw"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("ConversationHub inaheshimu faragha yako. Tunakusanya taarifa zinazohitajika kwa ajili ya akaunti, kuwaunganisha watumiaji na watoa huduma, na kuwezesha maombi ya miadi. Taarifa zinaweza kushirikishwa na watoa huduma husika ili kushughulikia maombi au kutolewa pale sheria inapohitaji. Tunatumia hatua zinazofaa kulinda taarifa za watumiaji. Epuka kutuma taarifa nyeti zisizo za lazima. Kwa kutumia mfumo, unakubaliana na sera hii.")));

		mockMvc.perform(get("/terms-of-service").param("lang", "en"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("ConversationHub connects users with institutions and independent service providers. The platform facilitates appointment requests but does not guarantee provider availability or service outcomes. Users must provide accurate information, respect others, and use the platform lawfully. Providers remain responsible for their services and professional conduct. ConversationHub is not an emergency service. By accessing the platform, users agree to these terms.")));

		mockMvc.perform(get("/terms-of-service").param("lang", "sw"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("ConversationHub huwaunganisha watumiaji na taasisi pamoja na watoa huduma binafsi. Mfumo hurahisisha maombi ya miadi lakini hauhakikishi upatikanaji wa watoa huduma au matokeo ya huduma. Watumiaji wanapaswa kutoa taarifa sahihi, kuheshimu wengine na kutumia mfumo kwa mujibu wa sheria. Watoa huduma wanawajibika kwa huduma na mwenendo wao wa kitaaluma. ConversationHub si huduma ya dharura. Kwa kutumia mfumo, mtumiaji anakubaliana na masharti haya.")));
	}

	@Test
	void footerRendersRequestedContactAndSocialLinks() throws Exception {
		mockMvc.perform(get("/").param("lang", "en"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("href=\"/#contacts\"")))
				.andExpect(content().string(containsString("id=\"contacts\"")))
				.andExpect(content().string(containsString(">Contacts</span>")))
				.andExpect(content().string(containsString("href=\"tel:+255627292161\"")))
				.andExpect(content().string(containsString("href=\"https://wa.me/255627292161\"")))
				.andExpect(content().string(containsString("href=\"mailto:conversationhub@admin.co.tz\"")))
				.andExpect(content().string(containsString("https://www.instagram.com/infotech_.tz?avpt=MXZ6ZWZhdXVmdW03ZQ==")))
				.andExpect(content().string(containsString("https://www.facebook.com/share/1KLC5rdSXu/")))
				.andExpect(content().string(containsString("https://youtube.com/@infotech_tz?si=68o4ksDyNi8NMWRQ")))
				.andExpect(content().string(containsString("https://www.linkedin.com/in/atukuzwe-nyaumba-452135382?utm_source=share_via")))
				.andExpect(content().string(containsString("href=\"/privacy-policy\"")))
				.andExpect(content().string(containsString("href=\"/terms-of-service\"")))
				.andExpect(content().string(containsString("target=\"_blank\" rel=\"noopener noreferrer\"")))
				.andExpect(content().string(containsString("Privacy Policy")))
				.andExpect(content().string(containsString("Terms of Service")))
				.andExpect(content().string(containsString("© 2026 ConversationHub. All Rights Reserved.")))
				.andExpect(content().string(org.hamcrest.Matchers.not(containsString("English / Kiswahili"))))
				.andExpect(content().string(org.hamcrest.Matchers.not(containsString("In-app notifications"))));

		mockMvc.perform(get("/").param("lang", "sw"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("href=\"/#contacts\"")))
				.andExpect(content().string(containsString(">Mawasiliano</span>")))
				.andExpect(content().string(containsString("Mawasiliano")))
				.andExpect(content().string(containsString("Mitandao ya Kijamii")))
				.andExpect(content().string(containsString("Sera ya Faragha")))
				.andExpect(content().string(containsString("Masharti ya Matumizi")))
				.andExpect(content().string(containsString("© 2026 ConversationHub. Haki Zote Zimehifadhiwa.")))
				.andExpect(content().string(org.hamcrest.Matchers.not(containsString("Contact Information"))));
	}

	@Test
	void homeServicesSectionLinksToCategoryInstitutionDirectories() throws Exception {
		mockMvc.perform(get("/").param("lang", "en"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("href=\"#services\"")))
				.andExpect(content().string(containsString("href=\"/#services\"")))
				.andExpect(content().string(containsString("id=\"services\"")))
				.andExpect(content().string(containsString("Explore Our Services")))
				.andExpect(content().string(containsString("Find the right support and connect with the appropriate service provider.")))
				.andExpect(content().string(containsString("How The Platform Works?")))
				.andExpect(content().string(containsString("Discover services, connect with the right provider, and request your appointment through six simple steps.")))
				.andExpect(content().string(containsString("Institutional Appointments")))
				.andExpect(content().string(containsString("Healthcare Appointments")))
				.andExpect(content().string(containsString("Counselling &amp; Comforting")))
				.andExpect(content().string(containsString("Pastoral Support")))
				.andExpect(content().string(containsString("/category/INSTITUTIONAL/institutions")))
				.andExpect(content().string(containsString("/category/HEALTHCARE/institutions")))
				.andExpect(content().string(containsString("/category/COUNSELLING_COMFORTING/institutions")))
				.andExpect(content().string(containsString("/category/PASTORAL/institutions")))
				.andExpect(content().string(org.hamcrest.Matchers.not(containsString("Browse all services"))))
				.andExpect(content().string(org.hamcrest.Matchers.not(containsString("id=\"servicesMenu\""))))
				.andExpect(content().string(org.hamcrest.Matchers.not(containsString("id=\"mobileServicesMenu\""))));

		for (String category : new String[] {"INSTITUTIONAL", "HEALTHCARE", "COUNSELLING_COMFORTING", "PASTORAL"}) {
			mockMvc.perform(get("/services").param("category", category))
					.andExpect(status().isOk());
		}
	}

	@Test
	void howItWorksRendersSixOrderedRadialStages() throws Exception {
		String homepage = mockMvc.perform(get("/").param("lang", "en"))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();

		org.junit.jupiter.api.Assertions.assertTrue(homepage.contains("class=\"how-process-diagram\""));
		org.junit.jupiter.api.Assertions.assertTrue(homepage.contains("class=\"how-process-connectors\""));
		org.junit.jupiter.api.Assertions.assertTrue(homepage.contains("src=\"/images/logo.png\""));
		assertEquals(6, homepage.split("class=\"how-it-works-step glass process-stage process-stage-", -1).length - 1);

		String[] stages = {
				"Discover a Service",
				"Choose Your Provider",
				"Create Your Account",
				"Request an Appointment",
				"Await the Decision",
				"Appointment Confirmed"
		};
		int previousStage = -1;
		for (String stage : stages) {
			int stagePosition = homepage.indexOf(stage);
			org.junit.jupiter.api.Assertions.assertTrue(stagePosition > previousStage, stage);
			previousStage = stagePosition;
		}
	}

	@Test
	void whyChooseEditorialSectionRendersSixFeaturesInEnglishAndSwahili() throws Exception {
		String english = mockMvc.perform(get("/").param("lang", "en"))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();

		assertEquals(6, english.split("class=\"why-feature\"", -1).length - 1);
		assertEquals(6, english.split("class=\"why-feature-check\"", -1).length - 1);
		assertEquals(1, english.split("class=\"home-why-section\"", -1).length - 1);
		int howSectionStart = english.indexOf("<section id=\"how-it-works\"");
		int howSectionEnd = english.indexOf("</section>", howSectionStart);
		int whySectionStart = english.indexOf("<section class=\"home-why-section\"");
		org.junit.jupiter.api.Assertions.assertTrue(howSectionStart >= 0);
		org.junit.jupiter.api.Assertions.assertTrue(howSectionEnd >= 0);
		org.junit.jupiter.api.Assertions.assertTrue(whySectionStart > howSectionEnd);
		org.junit.jupiter.api.Assertions.assertFalse(english.contains("why-feature-statement"));
		org.junit.jupiter.api.Assertions.assertFalse(english.contains("why-feature-bullets"));
		for (String text : new String[] {
				"Why Choose Conversation Hub?",
				"One Platform for Multiple Services",
				"Verified Provider Information",
				"Availability Before You Request",
				"A Clear Appointment Process",
				"English and Kiswahili Access",
				"Browse Before Registering"
		}) {
			org.junit.jupiter.api.Assertions.assertTrue(english.contains(text), text);
		}
		org.junit.jupiter.api.Assertions.assertFalse(english.contains("Discover services across institutions"));

		String swahili = mockMvc.perform(get("/").param("lang", "sw"))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();

		assertEquals(6, swahili.split("class=\"why-feature\"", -1).length - 1);
		org.junit.jupiter.api.Assertions.assertTrue(swahili.contains("Jukwaa Moja kwa Huduma Mbalimbali"));
		org.junit.jupiter.api.Assertions.assertTrue(swahili.contains("Upatikanaji Kabla ya Kuomba"));
	}
}
