package kr.visitkorea.witheval.web;

import kr.visitkorea.witheval.config.WithEvalProperties;
import kr.visitkorea.witheval.service.OpenAiConnectivityService;
import kr.visitkorea.witheval.service.OpenAiModelResolver;
import kr.visitkorea.witheval.service.dto.OpenAiHealthReport;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/settings")
public class SettingsController {

    private final WithEvalProperties properties;
    private final OpenAiConnectivityService openAiConnectivityService;

    public SettingsController(WithEvalProperties properties, OpenAiConnectivityService openAiConnectivityService) {
        this.properties = properties;
        this.openAiConnectivityService = openAiConnectivityService;
    }

    @GetMapping
    public String connection(Model model) {
        model.addAttribute("activeTop", "settings");
        model.addAttribute("activeSide", "conn");
        model.addAttribute("sideMenu", NavMenu.SETTINGS_SIDEBAR);
        model.addAttribute("sideTitle", "설정");
        model.addAttribute("props", properties);
        model.addAttribute("openAiConfigured", properties.getOpenai().isConfigured());
        model.addAttribute("datalabConfigured", properties.getAuth().isConfigured());
        return "settings/connection";
    }

    @GetMapping("/openai")
    public String openAiDiagnostic(Model model) {
        model.addAttribute("activeTop", "settings");
        model.addAttribute("activeSide", "openai");
        model.addAttribute("sideMenu", NavMenu.SETTINGS_SIDEBAR);
        model.addAttribute("sideTitle", "설정");
        model.addAttribute("props", properties);
        model.addAttribute(
                "apiKeyHint",
                OpenAiConnectivityService.maskApiKey(properties.getOpenai().getApiKey()));
        model.addAttribute(
                "apiModel",
                OpenAiModelResolver.forChatCompletions(properties.getOpenai().getModel()));
        return "settings/openai";
    }

    @PostMapping("/openai/probe")
    public String probeOpenAi(Model model) {
        OpenAiHealthReport report = openAiConnectivityService.probe();
        model.addAttribute("activeTop", "settings");
        model.addAttribute("activeSide", "openai");
        model.addAttribute("sideMenu", NavMenu.SETTINGS_SIDEBAR);
        model.addAttribute("sideTitle", "설정");
        model.addAttribute("props", properties);
        model.addAttribute("apiKeyHint", report.apiKeyHint());
        model.addAttribute("apiModel", report.apiModel());
        model.addAttribute("report", report);
        return "settings/openai";
    }

    @GetMapping("/rubric")
    public String rubric(Model model) {
        model.addAttribute("activeTop", "settings");
        model.addAttribute("activeSide", "rubric");
        model.addAttribute("sideMenu", NavMenu.SETTINGS_SIDEBAR);
        model.addAttribute("sideTitle", "설정");
        return "settings/rubric";
    }
}