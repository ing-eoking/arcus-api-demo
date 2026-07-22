package com.jam2in.demo.web;

import java.util.Map;

import com.jam2in.demo.client.ArcusClientRegistry;
import com.jam2in.demo.client.ManagedArcusClient;
import com.jam2in.demo.operation.AttributeOperations;
import com.jam2in.demo.operation.BTreeOperations;
import com.jam2in.demo.operation.FrontCacheOperations;
import com.jam2in.demo.operation.KeyValueOperations;
import com.jam2in.demo.operation.ListOperations;
import com.jam2in.demo.operation.MapOperations;
import com.jam2in.demo.operation.OperationResult;
import com.jam2in.demo.operation.ParamException;
import com.jam2in.demo.operation.Params;
import com.jam2in.demo.operation.SetOperations;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/clients/{clientId}")
public class OperationController {

    private final ArcusClientRegistry registry;
    private final KeyValueOperations keyValueOperations;
    private final ListOperations listOperations;
    private final SetOperations setOperations;
    private final MapOperations mapOperations;
    private final BTreeOperations bTreeOperations;
    private final AttributeOperations attributeOperations;
    private final FrontCacheOperations frontCacheOperations;

    public OperationController(ArcusClientRegistry registry,
                               KeyValueOperations keyValueOperations,
                               ListOperations listOperations,
                               SetOperations setOperations,
                               MapOperations mapOperations,
                               BTreeOperations bTreeOperations,
                               AttributeOperations attributeOperations,
                               FrontCacheOperations frontCacheOperations) {
        this.registry = registry;
        this.keyValueOperations = keyValueOperations;
        this.listOperations = listOperations;
        this.setOperations = setOperations;
        this.mapOperations = mapOperations;
        this.bTreeOperations = bTreeOperations;
        this.attributeOperations = attributeOperations;
        this.frontCacheOperations = frontCacheOperations;
    }

    @PostMapping("/{category}/{op}")
    public OperationResult execute(@PathVariable String clientId,
                                   @PathVariable String category,
                                   @PathVariable String op,
                                   @RequestParam Map<String, String> form) {
        ManagedArcusClient client = registry.get(clientId);
        if (client == null) {
            return OperationResult.fail(op, "client not found: " + clientId, 0);
        }
        Params params = Params.fromForm(form);
        try {
            return switch (category) {
                case "kv" -> keyValueOperations.execute(client.getPool(), op, params);
                case "list" -> listOperations.execute(client.getPool(), op, params);
                case "set" -> setOperations.execute(client.getPool(), op, params);
                case "map" -> mapOperations.execute(client.getPool(), op, params);
                case "btree" -> bTreeOperations.execute(client.getPool(), op, params);
                case "attr" -> attributeOperations.execute(client.getPool(), op, params);
                case "fc" -> frontCacheOperations.execute(client.getPool(), op, params);
                default -> OperationResult.fail(op, "unknown category: " + category, 0);
            };
        } catch (ParamException e) {
            return OperationResult.fail(op, e.getMessage(), 0);
        }
    }
}
