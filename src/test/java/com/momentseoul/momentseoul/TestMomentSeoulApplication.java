package com.momentseoul.momentseoul;

import org.springframework.boot.SpringApplication;

public class TestMomentSeoulApplication {

    public static void main(String[] args) {
        SpringApplication.from(MomentSeoulApplication::main).with(TestcontainersConfiguration.class).run(args);
    }

}
