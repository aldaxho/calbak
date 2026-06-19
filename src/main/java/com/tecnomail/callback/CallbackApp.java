package com.tecnomail.callback;

public final class CallbackApp {
    private CallbackApp() {
    }

    public static void main(String[] args) throws Exception {
        Config config = Config.fromEnvironment();
        ConexionBD conexionBD = new ConexionBD(config);
        CallbackDAO callbackDAO = new CallbackDAO(conexionBD);
        callbackDAO.crearTablaSiNoExiste();

        PagoFacilCallbackServer server = new PagoFacilCallbackServer(config, callbackDAO);
        server.start();
    }
}
