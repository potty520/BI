package com.rbi.config;

import com.rbi.engine.FormulaEngine;
import com.rbi.entity.Plugin;
import com.rbi.mapper.PluginMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PluginLoader implements ApplicationRunner {

    private final PluginMapper pluginMapper;

    @Override
    public void run(ApplicationArguments args) {
        reload();
    }

    public int reload() {
        FormulaEngine.PLUGINS.clear();
        int n = 0;
        for (Plugin plugin : pluginMapper.selectList(null)) {
            if (plugin.getEnabled() != null && plugin.getEnabled() == 0) continue;
            if (plugin.getName() == null || plugin.getBody() == null) continue;
            FormulaEngine.PLUGINS.put(plugin.getName().trim().toUpperCase(java.util.Locale.ROOT), plugin.getBody());
            n++;
        }
        return n;
    }
}
