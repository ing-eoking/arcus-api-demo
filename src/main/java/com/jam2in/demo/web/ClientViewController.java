package com.jam2in.demo.web;

import com.jam2in.demo.client.ArcusClientConfig;
import com.jam2in.demo.client.ArcusClientRegistry;
import com.jam2in.demo.client.ManagedArcusClient;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@Controller
public class ClientViewController {

    private final ArcusClientRegistry registry;

    public ClientViewController(ArcusClientRegistry registry) {
        this.registry = registry;
    }

    @GetMapping("/")
    public String clients(Model model) {
        model.addAttribute("clients", registry.list());
        if (!model.containsAttribute("config")) {
            model.addAttribute("config", new ArcusClientConfig());
        }
        return "clients";
    }

    @GetMapping("/clients/{id}")
    public String detail(@PathVariable String id, Model model) {
        ManagedArcusClient client = registry.get(id);
        if (client == null) {
            return "redirect:/";
        }
        model.addAttribute("client", client);
        return "client-detail";
    }
}
