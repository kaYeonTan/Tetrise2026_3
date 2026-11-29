package kr.ac.jbnu.se.tetris.ui.router;

public class GuardResult {

	public enum Decision {
		ALLOW,
		DENY,
		REDIRECT
	}

	public final Decision decision;
	public final Route redirectRoute;
	public final RouteParams params;

	public GuardResult(Decision decision, Route redirectRoute, RouteParams params) {
		this.decision = decision;
		this.redirectRoute = redirectRoute;
		this.params = params;
	}

	public static GuardResult allow() {
		return new GuardResult(Decision.ALLOW, null, EmptyRouteParams.INSTANCE);
	}

	public static GuardResult deny() {
		return new GuardResult(Decision.DENY, null, EmptyRouteParams.INSTANCE);
	}

	public static GuardResult redirect(Route route, RouteParams params) {
		return new GuardResult(Decision.REDIRECT, route, params != null ? params : EmptyRouteParams.INSTANCE);
	}
}
