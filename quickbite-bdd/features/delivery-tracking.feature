Feature: Delivery tracking and administration
  Customers track their own orders and administrators manage delivery progress.
  Demo location updates are simulations, never real fulfillment.

  Scenario: Customers see refreshed demo driver locations
    Given I am signed in with a tracked demo order
    When I open the tracked order
    Then I see the simulated delivery and driver location
    When the demo driver location changes on the server
    Then the customer tracking view refreshes the driver location

  Scenario: Administrators manage demo delivery
    Given I am an administrator with a demo order
    When I open the admin dashboard
    Then I see separate real and demo statistics
    When I start the demo delivery simulation
    And I assign a demo driver and update their location
    Then the saved demo delivery is visible on the dashboard

  Scenario: Customers cannot access the admin dashboard
    Given I am signed in with a tracked demo order
    When I open the admin dashboard
    Then I am told that administrator access is required

  Scenario: Tracking failures can be retried without hiding order details
    Given I am signed in with a tracked demo order
    And the tracking service is unavailable
    When I open the tracked order
    Then I see a tracking error and my order details
    When I retry delivery tracking
    Then I see the simulated delivery and driver location
