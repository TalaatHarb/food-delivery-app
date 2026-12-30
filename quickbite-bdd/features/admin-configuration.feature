Feature: Administrator configuration
  Administrators control feature flags and the AI assistant settings.

  Scenario: Administrators turn a feature flag on
    Given I am an administrator with the AI assistant feature off
    When I open the feature flags page
    And I turn on the AI_ASSISTANT feature
    Then the AI_ASSISTANT feature is on

  Scenario: Administrators edit the AI assistant settings in accordion sections
    Given I am an administrator with the AI assistant feature off
    When I open the AI assistant settings page
    And I change the assistant model name to "llama3.2:3b"
    And I save the assistant settings
    Then the assistant settings are saved with model "llama3.2:3b"

  Scenario: Customers cannot open the configuration pages
    Given I am a signed-in customer
    When I open the feature flags page
    Then I am told that administrator access is required
