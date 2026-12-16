import json
import os
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

STORIES = (
    ("MT-29", "Register users and manage municipal accounts"),
    ("MT-30", "Sign in and access role-specific features"),
    ("MT-31", "Register vehicle types and vehicles"),
    ("MT-32", "Manage the vehicle lifecycle"),
    ("MT-33", "Register hubs and distribute vehicles"),
    ("MT-34", "Monitor hub occupancy"),
    ("MT-35", "Browse and filter vehicles"),
    ("MT-36", "Receive a vehicle recommendation"),
    ("MT-37", "Reserve a vehicle without conflicts"),
    ("MT-38", "Cancel or expire a reservation"),
    ("MT-39", "Start and end a trip"),
    ("MT-40", "Review active and past trips"),
    ("MT-41", "Charge deposits and overtime through a test adapter"),
    ("MT-42", "Consult payment history per team"),
    ("MT-43", "Run the independent telemetry simulator"),
    ("MT-44", "Consume telemetry and display live vehicle status"),
    ("MT-45", "Block vehicles with low battery or faults"),
    ("MT-46", "Create and track maintenance tickets"),
    ("MT-47", "Report a vehicle problem from the field"),
    ("MT-48", "Close a repair from a phone"),
    ("MT-49", "Create maintenance tickets automatically from telemetry"),
    ("MT-50", "Configure municipal rules of use"),
    ("MT-51", "Consult municipal service indicators"),
)

GET_TESTS = """
query StoryTests($jql: String!, $start: Int!) {
  getTests(jql: $jql, limit: 100, start: $start) {
    total
    results {
      issueId
      projectId
      folder { path }
    }
  }
}
"""

GET_FOLDERS = """
query StoryFolders($projectId: String!) {
  getFolders(projectId: $projectId) { path }
}
"""

CREATE_FOLDER = """
mutation CreateStoryFolder($projectId: String!, $path: String!, $testIssueIds: [String]!) {
  createFolder(projectId: $projectId, path: $path, testIssueIds: $testIssueIds) {
    folder { path }
    warnings
  }
}
"""

ADD_TESTS_TO_FOLDER = """
mutation AddStoryTests($projectId: String!, $path: String!, $testIssueIds: [String]!) {
  addTestsToFolder(projectId: $projectId, path: $path, testIssueIds: $testIssueIds) {
    folder { path }
    warnings
  }
}
"""


def graphql(token, query, variables):
    request = Request(
        "https://xray.cloud.getxray.app/api/v2/graphql",
        data=json.dumps({"query": query, "variables": variables}).encode(),
        headers={
            "Authorization": f"Bearer {token}",
            "Content-Type": "application/json",
        },
        method="POST",
    )
    try:
        with urlopen(request, timeout=60) as response:
            payload = json.load(response)
    except (HTTPError, URLError) as error:
        raise RuntimeError(f"Xray GraphQL request failed: {error}") from error
    if payload.get("errors"):
        raise RuntimeError(f"Xray GraphQL returned errors: {payload['errors']}")
    return payload["data"]


def story_tests(token, story_key):
    jql = f'project = MT AND issue in linkedIssues("{story_key}")'
    tests = []
    start = 0
    while True:
        result = graphql(token, GET_TESTS, {"jql": jql, "start": start})["getTests"]
        tests.extend(result["results"])
        start += len(result["results"])
        if start >= result["total"] or not result["results"]:
            return tests


def organize(token):
    assigned = set()
    folders_to_tests = {}
    project_id = None

    for story_key, summary in STORIES:
        folder_path = f"/{story_key} - {summary}"
        for test in story_tests(token, story_key):
            issue_id = test["issueId"]
            if issue_id in assigned:
                continue
            assigned.add(issue_id)
            project_id = project_id or test["projectId"]
            current_folder = (test.get("folder") or {}).get("path")
            if current_folder != folder_path:
                folders_to_tests.setdefault(folder_path, []).append(issue_id)

    if not folders_to_tests:
        print("No Story-linked Xray Tests need folder placement.")
        return
    if not project_id:
        raise RuntimeError("Could not determine the Xray project id.")

    existing = {
        folder["path"]
        for folder in graphql(token, GET_FOLDERS, {"projectId": project_id})["getFolders"]
    }
    for path, issue_ids in folders_to_tests.items():
        mutation = CREATE_FOLDER if path not in existing else ADD_TESTS_TO_FOLDER
        graphql(
            token,
            mutation,
            {"projectId": project_id, "path": path, "testIssueIds": issue_ids},
        )
        print(f"Placed {len(issue_ids)} Tests in {path}")
        existing.add(path)


if __name__ == "__main__":
    xray_token = os.environ.get("XRAY_TOKEN")
    if not xray_token:
        raise SystemExit("Missing XRAY_TOKEN.")
    organize(xray_token)
