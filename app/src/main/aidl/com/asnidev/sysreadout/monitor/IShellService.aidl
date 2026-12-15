package com.asnidev.sysreadout.monitor;

interface IShellService {
    String exec(String cmd);
    String readFile(String path);
    void destroy();
}
