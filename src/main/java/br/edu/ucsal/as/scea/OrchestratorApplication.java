package br.edu.ucsal.as.scea;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * The orchestrator of the SCEA (ORQ-01, D46): runs the operations that write in more than one service as
 * sagas, calling each service in order and undoing the steps already done when one fails. No database and
 * no business rule of its own: the rules stay in the services.
 */
@SpringBootApplication
public class OrchestratorApplication {

	public static void main(String[] args) {
		SpringApplication.run(OrchestratorApplication.class, args);
	}

}
