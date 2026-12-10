BUILD_DIR ?= build
PREFIX ?= /usr/local

all:
	cmake -S . -B $(BUILD_DIR) -DCMAKE_INSTALL_PREFIX=$(PREFIX)
	cmake --build $(BUILD_DIR)

test: all
	ctest --test-dir $(BUILD_DIR) --output-on-failure

install:
	@test -f $(BUILD_DIR)/telemetry-agent || { echo "Run 'make' first (as your user)"; exit 1; }
	cmake --install $(BUILD_DIR)
	@echo "Next: edit /etc/telemetry-agent/agent.conf, then: systemctl daemon-reload && systemctl enable --now telemetry-agent"

uninstall:
	-systemctl disable --now telemetry-agent
	xargs rm -f < $(BUILD_DIR)/install_manifest.txt

clean:
	rm -rf $(BUILD_DIR)

.PHONY: all test install uninstall clean
