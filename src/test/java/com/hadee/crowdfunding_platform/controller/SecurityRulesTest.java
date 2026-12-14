package com.hadee.crowdfunding_platform.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.hadee.crowdfunding_platform.config.SecurityConfig;
import com.hadee.crowdfunding_platform.repository.UserRepository;
import com.hadee.crowdfunding_platform.service.AuthService;
import com.hadee.crowdfunding_platform.service.CampaignService;
import com.hadee.crowdfunding_platform.service.DonationQueryService;
import com.hadee.crowdfunding_platform.service.DonationService;
import com.hadee.crowdfunding_platform.service.EmailVerificationService;
import com.hadee.crowdfunding_platform.service.JwtService;
import com.hadee.crowdfunding_platform.service.PayoutAdminService;
import com.hadee.crowdfunding_platform.service.WebhookService;

// Loads only the web layer (controllers + security + error handler), no database.
@WebMvcTest(controllers = {
        AdminPayoutController.class,
        CampaignController.class,
        DonationController.class,
        WebhookController.class,
        AuthController.class })
@Import(SecurityConfig.class)
class SecurityRulesTest {

    @Autowired
    private MockMvc mvc;

    // The JWT filter needs these two; the services are replaced by empty fakes.
    @MockitoBean private JwtService jwtService;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private PayoutAdminService payoutAdminService;
    @MockitoBean private CampaignService campaignService;
    @MockitoBean private DonationService donationService;
    @MockitoBean private DonationQueryService donationQueryService;
    @MockitoBean private WebhookService webhookService;
    @MockitoBean private AuthService authService;
    @MockitoBean private EmailVerificationService emailVerificationService;

    // ---------- who may enter the admin area ----------

    @Test
    void adminUrl_withoutToken_is401_inOurJsonFormat() throws Exception {
        mvc.perform(get("/api/admin/payouts"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Authentication required"));
    }

    @Test
    @WithMockUser(roles = "USER")
    void adminUrl_asNormalUser_is403() throws Exception {
        mvc.perform(get("/api/admin/payouts"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("You do not have permission to do this"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminUrl_asAdmin_is200() throws Exception {
        when(payoutAdminService.list(any())).thenReturn(List.of());
        mvc.perform(get("/api/admin/payouts"))
                .andExpect(status().isOk());
    }

    // ---------- public and private URLs ----------

    @Test
    void campaignList_isPublic() throws Exception {
        mvc.perform(get("/api/campaigns"))
                .andExpect(status().isOk());
    }

    @Test
    void myCampaigns_withoutToken_is401() throws Exception {
        mvc.perform(get("/api/campaigns/my"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createDonation_withoutToken_is401() throws Exception {
        mvc.perform(post("/api/donations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void webhook_needsNoLoginToken() throws Exception {
        // the signature (checked inside WebhookService) protects it, not a login
        when(webhookService.receive(any(), any(), any())).thenReturn(false);
        mvc.perform(post("/api/webhooks/razorpay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
    }

    // ---------- error format ----------

    @Test
    void login_withEmptyBody_is400_withFieldErrors() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void login_withVeryLongPassword_is400() throws Exception {
        String body = "{\"email\":\"a@b.com\",\"password\":\"" + "a".repeat(80) + "\"}";
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    @WithMockUser
    void wrongMethod_is405_inOurJsonFormat() throws Exception {
        mvc.perform(get("/api/donations/verify"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));
    }

    @Test
    void unexpectedError_is500_andHidesTheRealMessage() throws Exception {
        when(campaignService.list(any(), any(), any(), any(), anyInt(), anyInt()))
                .thenThrow(new RuntimeException("secret database detail"));

        mvc.perform(get("/api/campaigns"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.error", not(containsString("secret"))));
    }
}