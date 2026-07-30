package com.jam2in.demo.web;

import com.jam2in.demo.client.ArcusClientConfig;
import com.jam2in.demo.client.ArcusClientRegistry;
import com.jam2in.demo.client.ManagedArcusClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class ClientController {

    private static final Logger log = LoggerFactory.getLogger(ClientController.class);

    private final ArcusClientRegistry registry;

    public ClientController(ArcusClientRegistry registry) {
        this.registry = registry;
    }

    @PostMapping("/clients")
    public String create(@ModelAttribute("config") ArcusClientConfig config, RedirectAttributes ra) {
        try {
            ManagedArcusClient client = registry.create(config);
            ra.addFlashAttribute("message", "클라이언트 생성됨: " + client.getId());
        } catch (IllegalArgumentException e) {
            // name validation / duplicate: show the message only, without the class name
            ra.addFlashAttribute("error", "클라이언트 생성 실패 — " + e.getMessage());
            ra.addFlashAttribute("config", config);
        } catch (Exception e) {
            // Log the full stack trace so the underlying cause (e.g. what actually made
            // ArcusClient init fail) is visible in the server log, not just the top-level message.
            log.error("클라이언트 생성 실패 (name={}, zk={}, serviceCode={})",
                    config.getName(), config.getZkAddress(), config.getServiceCode(), e);
            Throwable root = e;
            while (root.getCause() != null && root.getCause() != root) {
                root = root.getCause();
            }
            String detail = e.getMessage() == null ? "" : ": " + e.getMessage();
            String cause = root == e ? ""
                    : " (원인: " + root.getClass().getSimpleName()
                      + (root.getMessage() == null ? "" : ": " + root.getMessage()) + ")";
            ra.addFlashAttribute("error",
                    "클라이언트 생성 실패 — " + e.getClass().getSimpleName() + detail + cause);
            ra.addFlashAttribute("config", config);
        }
        return "redirect:/";
    }

    @PostMapping("/clients/{id}/delete")
    public String delete(@PathVariable String id, RedirectAttributes ra) {
        if (registry.remove(id)) {
            ra.addFlashAttribute("message", "클라이언트 삭제됨: " + id);
        } else {
            ra.addFlashAttribute("error", "클라이언트를 찾을 수 없음: " + id);
        }
        return "redirect:/";
    }
}
