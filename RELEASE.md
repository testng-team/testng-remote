Release Remote TestNG
====

### Perform release

1. Create a release branch like `release/1.6.0`
2. Go to https://github.com/testng-team/testng-remote/actions/workflows/release.yml
    * Select the `branch` you just created: `release/1.6.0`
    * Set `releaseVersion`: the new release version, for example, `1.6.0`
    * Set `developmentVersion`: the next development version, for example, `1.6.1-SNAPSHOT` 
3. Merge the release branch without squashing to retain the git tag

### Check the release before it is public

Do this when the published coordinates or the publishing setup change, as for 2.0. Maven Central does not let you
change or remove a version.

1. Generate the signed bundle without the upload. This needs a GPG key, and no account for Maven Central:

   ```bash
   ./mvnw -P deploy -DskipTests -DskipUpload=true clean deploy
   ```

   A snapshot gives no bundle, so set the release version first, in a copy of the repository.
2. Inspect `target/central-publishing/central-bundle.zip`. It must have each module under `org/testng/` and each POM of
   `relocation/` under `org/testng/testng-remote/`, all with their signatures.
3. In the release branch, set `autoPublish` to `false` in the `central-publishing-maven-plugin` of `pom.xml`. With `true`,
   the release is public as soon as Maven Central has validated it.
4. After the workflow, check the deployment on https://central.sonatype.com/publishing/deployments and publish it there.
   Then set `autoPublish` back to `true`.
